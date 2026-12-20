package com.checkflist.ui;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Category;
import com.checkflist.model.Film;
import com.checkflist.model.Franchise;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;
import com.checkflist.service.ArtworkService;

import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.StringConverter;

/**
 * Diálogo modal para dar de alta o editar una obra, con campos dinámicos según
 * el tipo seleccionado y copia asíncrona de la imagen de portada a
 * {@code covers/}.
 */
public class ArtworkFormDialog extends Stage {

    private static final String RUTA_ESTILOS = "/ui/estilos.css";
    private static final Path CARPETA_PORTADAS = Path.of("covers");

    private final ArtworkService artworkService;
    private final Artwork obraExistente;

    private final ComboBox<ArtworkType> desplegableTipo = new ComboBox<>();
    private final TextField campoTitulo = new TextField();
    private final Button botonElegirImagen = new Button("Elegir archivo…");
    private final Label etiquetaArchivo = new Label("Sin imagen");
    private final TagSelector selectorCategorias;
    private final TagSelector selectorFranquicias;
    private final VBox bloqueEspecifico = new VBox(12);

    // Campos dinámicos por tipo
    private final TextField campoDuracion = new TextField();
    private final TextField campoTemporadas = new TextField();
    private final TextField campoEpisodios = new TextField();
    private final TextField campoPaginas = new TextField();
    private final TextField campoCapitulos = new TextField();
    private final CheckBox casillaPapel = new CheckBox("Papel");
    private final CheckBox casillaDigital = new CheckBox("Digital");
    private final CheckBox casillaAudiolibro = new CheckBox("Audiolibro");

    private final Label etiquetaError = new Label();
    private final Button botonCancelar = new Button("Cancelar");
    private final Button botonGuardar = new Button("Guardar obra");

    private File archivoImagenSeleccionado;
    private String rutaImagenActual;
    private boolean copiaEnCurso;
    private Artwork obraGuardada;

    private ArtworkFormDialog(
            Window owner,
            ArtworkService artworkService,
            ArtworkType defaultType,
            Artwork obraExistente) {
        this.artworkService = Objects.requireNonNull(artworkService, "El servicio de obras es obligatorio");
        this.obraExistente = obraExistente;

        Runnable ajustarTamanio = () -> {
            if (isShowing()) {
                sizeToScene();
            }
        };
        this.selectorCategorias = new TagSelector(
                artworkService.listCategories(null),
                "Elige una categoría o escribe una nueva",
                "Categorías",
                ajustarTamanio);
        this.selectorFranquicias = new TagSelector(
                artworkService.listFranchises(null),
                "Elige una franquicia o escribe una nueva",
                "Franquicias",
                ajustarTamanio);

        initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            initOwner(owner);
        }
        setResizable(false);

        boolean editando = obraExistente != null;
        String tituloModal = editando ? "Editar obra" : "Nueva obra";
        setTitle(tituloModal);

        VBox raiz = construirContenido(tituloModal, defaultType, editando);
        Scene scene = new Scene(raiz);
        cargarEstilos(scene, owner, raiz);
        setScene(scene);

        setMinWidth(480);
        raiz.setPrefWidth(520);

        scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ESCAPE && !copiaEnCurso) {
                evento.consume();
                close();
            }
        });

        setOnCloseRequest(evento -> {
            if (copiaEnCurso) {
                evento.consume();
            }
        });
    }

    /**
     * Crea el formulario en modo alta.
     *
     * @param owner ventana propietaria
     * @param artworkService servicio de obras
     * @param defaultType tipo de la pestaña activa, o {@code null} (usa película)
     * @return diálogo listo para mostrarse
     */
    public static ArtworkFormDialog forCreate(
            Window owner,
            ArtworkService artworkService,
            ArtworkType defaultType) {
        ArtworkType inicial = defaultType != null ? defaultType : ArtworkType.FILM;
        return new ArtworkFormDialog(owner, artworkService, inicial, null);
    }

    /**
     * Crea el formulario en modo edición con el tipo bloqueado y datos cargados.
     *
     * @param owner ventana propietaria
     * @param artworkService servicio de obras
     * @param existing obra existente a editar
     * @return diálogo listo para mostrarse
     */
    public static ArtworkFormDialog forEdit(
            Window owner,
            ArtworkService artworkService,
            Artwork existing) {
        Objects.requireNonNull(existing, "La obra a editar es obligatoria");
        return new ArtworkFormDialog(owner, artworkService, existing.getType(), existing);
    }

    /**
     * Muestra el diálogo de forma modal y devuelve la obra guardada si el
     * usuario confirmó el formulario.
     */
    public Optional<Artwork> showAndReturn() {
        showAndWait();
        return Optional.ofNullable(obraGuardada);
    }

    private VBox construirContenido(String tituloModal, ArtworkType defaultType, boolean editando) {
        Label encabezado = new Label(tituloModal);
        encabezado.getStyleClass().add("titulo-modal");

        configurarDesplegableTipo(defaultType, editando);

        campoTitulo.setPromptText("Título de la obra");

        campoDuracion.setPromptText("Ej.: 125");
        campoTemporadas.setPromptText("Ej.: 2");
        campoEpisodios.setPromptText("Ej.: 24");
        campoPaginas.setPromptText("Ej.: 450");
        campoCapitulos.setPromptText("Ej.: 32");

        etiquetaArchivo.getStyleClass().add("etiqueta-archivo");
        etiquetaArchivo.setTextOverrun(OverrunStyle.ELLIPSIS);
        HBox.setHgrow(etiquetaArchivo, Priority.ALWAYS);
        botonElegirImagen.setOnAction(evento -> elegirImagen());
        HBox filaImagen = new HBox(10, botonElegirImagen, etiquetaArchivo);
        filaImagen.setAlignment(Pos.CENTER_LEFT);

        VBox panelFormulario = new VBox(12,
                crearGrupoCampo("Tipo", desplegableTipo),
                crearGrupoCampo("Título", campoTitulo),
                crearGrupoCampo("Imagen (opcional)", filaImagen, botonElegirImagen),
                crearGrupoCampo("Categorías", selectorCategorias, selectorCategorias.getFocusControl()),
                crearGrupoCampo("Franquicias", selectorFranquicias, selectorFranquicias.getFocusControl()),
                bloqueEspecifico);
        panelFormulario.getStyleClass().add("formulario-panel");

        if (editando) {
            cargarDatosExistentes();
        }
        actualizarBloqueEspecifico(desplegableTipo.getValue());

        etiquetaError.getStyleClass().add("mensaje-error");
        etiquetaError.setWrapText(true);
        ocultarError();

        botonCancelar.setCancelButton(true);
        botonCancelar.setOnAction(evento -> {
            if (!copiaEnCurso) {
                close();
            }
        });

        botonGuardar.getStyleClass().add("boton-principal");
        botonGuardar.setDefaultButton(true);
        botonGuardar.setOnAction(evento -> guardar());

        HBox filaAcciones = new HBox(10, botonCancelar, botonGuardar);
        filaAcciones.setAlignment(Pos.CENTER_RIGHT);
        filaAcciones.getStyleClass().add("modal-acciones");

        VBox raiz = new VBox(14, encabezado, panelFormulario, etiquetaError, filaAcciones);
        raiz.getStyleClass().add("modal-contenedor");
        return raiz;
    }

    private void configurarDesplegableTipo(ArtworkType defaultType, boolean editando) {
        desplegableTipo.getItems().setAll(
                ArtworkType.FILM,
                ArtworkType.SERIE,
                ArtworkType.VIDEOGAME,
                ArtworkType.BOOK);
        desplegableTipo.setMaxWidth(Double.MAX_VALUE);
        desplegableTipo.setConverter(new StringConverter<>() {
            @Override
            public String toString(ArtworkType type) {
                return Formats.formatArtworkType(type);
            }

            @Override
            public ArtworkType fromString(String string) {
                return null;
            }
        });
        desplegableTipo.setCellFactory(listView -> new ListCell<>() {
            @Override
            protected void updateItem(ArtworkType item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : Formats.formatArtworkType(item));
            }
        });
        desplegableTipo.setValue(defaultType);
        desplegableTipo.setDisable(editando);
        desplegableTipo.valueProperty().addListener((obs, anterior, nuevo) -> {
            ocultarError();
            actualizarBloqueEspecifico(nuevo);
            if (isShowing()) {
                sizeToScene();
            }
        });
    }

    private void cargarDatosExistentes() {
        campoTitulo.setText(obraExistente.getTitle());
        rutaImagenActual = obraExistente.getImage();
        if (rutaImagenActual != null && !rutaImagenActual.isBlank()) {
            etiquetaArchivo.setText(Path.of(rutaImagenActual).getFileName().toString());
        } else {
            etiquetaArchivo.setText("Sin imagen");
        }

        if (obraExistente.getCategories() != null && !obraExistente.getCategories().isEmpty()) {
            selectorCategorias.setSelectedValues(obraExistente.getCategories().stream()
                    .map(Category::getCategory)
                    .toList());
        }
        if (obraExistente.getFranchises() != null && !obraExistente.getFranchises().isEmpty()) {
            selectorFranquicias.setSelectedValues(obraExistente.getFranchises().stream()
                    .map(Franchise::getFranchise)
                    .toList());
        }

        switch (obraExistente) {
            case Film film -> {
                if (film.getDuration() != null && film.getDuration() > 0) {
                    campoDuracion.setText(String.valueOf(Math.round(film.getDuration())));
                }
            }
            case Serie serie -> {
                if (serie.getDuration() != null && serie.getDuration() > 0) {
                    campoDuracion.setText(String.valueOf(Math.round(serie.getDuration())));
                }
                if (serie.getNumSeason() != null) {
                    campoTemporadas.setText(String.valueOf(serie.getNumSeason()));
                }
                if (serie.getNumEpisodes() != null) {
                    campoEpisodios.setText(String.valueOf(serie.getNumEpisodes()));
                }
            }
            case Videogame game -> {
                if (game.getDuration() != null && game.getDuration() > 0) {
                    campoDuracion.setText(String.valueOf(Math.round(game.getDuration())));
                }
            }
            case Book book -> {
                if (book.getNumPages() != null) {
                    campoPaginas.setText(String.valueOf(book.getNumPages()));
                }
                if (book.getNumChapters() != null) {
                    campoCapitulos.setText(String.valueOf(book.getNumChapters()));
                }
                List<BookFormat> formatos = book.getFormats();
                if (formatos != null) {
                    casillaPapel.setSelected(formatos.contains(BookFormat.PAPER));
                    casillaDigital.setSelected(formatos.contains(BookFormat.DIGITAL));
                    casillaAudiolibro.setSelected(formatos.contains(BookFormat.AUDIOBOOK));
                }
            }
            default -> {
            }
        }
    }

    private void actualizarBloqueEspecifico(ArtworkType tipo) {
        bloqueEspecifico.getChildren().clear();
        if (tipo == null) {
            return;
        }
        switch (tipo) {
            case FILM, VIDEOGAME -> bloqueEspecifico.getChildren().add(
                    crearGrupoCampo("Duración (minutos)", campoDuracion));
            case SERIE -> {
                VBox grupoTemporadas = crearGrupoCampo("Temporadas", campoTemporadas);
                VBox grupoEpisodios = crearGrupoCampo("Episodios", campoEpisodios);
                HBox.setHgrow(grupoTemporadas, Priority.ALWAYS);
                HBox.setHgrow(grupoEpisodios, Priority.ALWAYS);
                HBox filaSerie = new HBox(12, grupoTemporadas, grupoEpisodios);

                bloqueEspecifico.getChildren().addAll(
                        crearGrupoCampo("Duración (minutos)", campoDuracion),
                        filaSerie);
            }
            case BOOK -> {
                VBox grupoPaginas = crearGrupoCampo("Páginas", campoPaginas);
                VBox grupoCapitulos = crearGrupoCampo("Capítulos", campoCapitulos);
                HBox.setHgrow(grupoPaginas, Priority.ALWAYS);
                HBox.setHgrow(grupoCapitulos, Priority.ALWAYS);
                HBox filaLibro = new HBox(12, grupoPaginas, grupoCapitulos);

                HBox filaFormatos = new HBox(16, casillaPapel, casillaDigital, casillaAudiolibro);
                filaFormatos.setAlignment(Pos.CENTER_LEFT);
                Label etiquetaFormatos = new Label("Formatos");
                etiquetaFormatos.getStyleClass().add("etiqueta-campo");
                etiquetaFormatos.setLabelFor(casillaPapel);

                bloqueEspecifico.getChildren().addAll(
                        filaLibro,
                        new VBox(6, etiquetaFormatos, filaFormatos));
            }
        }
    }

    private VBox crearGrupoCampo(String textoEtiqueta, javafx.scene.Node control) {
        return crearGrupoCampo(textoEtiqueta, control, control);
    }

    private VBox crearGrupoCampo(
            String textoEtiqueta,
            javafx.scene.Node contenido,
            javafx.scene.Node nodoDestinoEtiqueta) {
        Label etiqueta = new Label(textoEtiqueta);
        etiqueta.getStyleClass().add("etiqueta-campo");
        etiqueta.setLabelFor(nodoDestinoEtiqueta);
        return new VBox(5, etiqueta, contenido);
    }

    private void elegirImagen() {
        FileChooser selector = new FileChooser();
        selector.setTitle("Elegir imagen de portada");
        selector.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(
                        "Imágenes (*.png, *.jpg, *.jpeg, *.gif, *.webp)",
                        "*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp"));
        File seleccionado = selector.showOpenDialog(this);
        if (seleccionado != null) {
            archivoImagenSeleccionado = seleccionado;
            etiquetaArchivo.setText(seleccionado.getName());
            ocultarError();
        }
    }

    private void guardar() {
        ocultarError();
        String titulo = campoTitulo.getText();
        if (titulo == null || titulo.isBlank()) {
            mostrarError("El título es obligatorio.", campoTitulo);
            return;
        }

        ArtworkType tipo = desplegableTipo.getValue();
        Integer duracion = null;
        Integer temporadas = null;
        Integer episodios = null;
        Integer paginas = null;
        Integer capitulos = null;
        List<BookFormat> formatos = List.of();

        switch (tipo) {
            case FILM, VIDEOGAME -> {
                Optional<Integer> d = leerEnteroPositivo(campoDuracion,
                        "La duración debe ser un número entero positivo.");
                if (d == null) {
                    return;
                }
                duracion = d.orElse(null);
            }
            case SERIE -> {
                Optional<Integer> d = leerEnteroPositivo(campoDuracion,
                        "La duración debe ser un número entero positivo.");
                if (d == null) {
                    return;
                }
                Optional<Integer> t = leerEnteroPositivo(campoTemporadas,
                        "El número de temporadas debe ser un número entero positivo.");
                if (t == null) {
                    return;
                }
                Optional<Integer> e = leerEnteroPositivo(campoEpisodios,
                        "El número de episodios debe ser un número entero positivo.");
                if (e == null) {
                    return;
                }
                duracion = d.orElse(null);
                temporadas = t.orElse(null);
                episodios = e.orElse(null);
            }
            case BOOK -> {
                Optional<Integer> p = leerEnteroPositivo(campoPaginas,
                        "El número de páginas debe ser un número entero positivo.");
                if (p == null) {
                    return;
                }
                Optional<Integer> c = leerEnteroPositivo(campoCapitulos,
                        "El número de capítulos debe ser un número entero positivo.");
                if (c == null) {
                    return;
                }
                paginas = p.orElse(null);
                capitulos = c.orElse(null);
                formatos = leerFormatosSeleccionados();
            }
        }

        selectorCategorias.commitPendingInput();
        selectorFranquicias.commitPendingInput();
        List<Category> categorias = artworkService.resolveCategories(selectorCategorias.getSelectedValues());
        List<Franchise> franquicias = artworkService.resolveFranchises(selectorFranquicias.getSelectedValues());
        String tituloLimpio = titulo.trim();

        Integer duracionFinal = duracion;
        Integer temporadasFinal = temporadas;
        Integer episodiosFinal = episodios;
        Integer paginasFinal = paginas;
        Integer capitulosFinal = capitulos;
        List<BookFormat> formatosFinal = formatos;

        if (archivoImagenSeleccionado != null) {
            copiarImagenYGuardar(
                    archivoImagenSeleccionado,
                    tipo,
                    tituloLimpio,
                    categorias,
                    franquicias,
                    duracionFinal,
                    temporadasFinal,
                    episodiosFinal,
                    paginasFinal,
                    capitulosFinal,
                    formatosFinal);
        } else {
            persistirObra(
                    tipo,
                    tituloLimpio,
                    rutaImagenActual,
                    categorias,
                    franquicias,
                    duracionFinal,
                    temporadasFinal,
                    episodiosFinal,
                    paginasFinal,
                    capitulosFinal,
                    formatosFinal);
        }
    }

    private void copiarImagenYGuardar(
            File origen,
            ArtworkType tipo,
            String titulo,
            List<Category> categorias,
            List<Franchise> franquicias,
            Integer duracion,
            Integer temporadas,
            Integer episodios,
            Integer paginas,
            Integer capitulos,
            List<BookFormat> formatos) {
        establecerCopiaEnCurso(true);

        Task<String> tareaCopia = new Task<>() {
            @Override
            protected String call() throws IOException {
                Files.createDirectories(CARPETA_PORTADAS);
                String nombreDestino = construirNombreDestino(origen.getName());
                Path destino = CARPETA_PORTADAS.resolve(nombreDestino);
                Files.copy(origen.toPath(), destino, StandardCopyOption.REPLACE_EXISTING);
                return destino.toString();
            }
        };

        tareaCopia.setOnSucceeded(evento -> {
            establecerCopiaEnCurso(false);
            String rutaCopiada = tareaCopia.getValue();
            persistirObra(
                    tipo,
                    titulo,
                    rutaCopiada,
                    categorias,
                    franquicias,
                    duracion,
                    temporadas,
                    episodios,
                    paginas,
                    capitulos,
                    formatos);
        });

        tareaCopia.setOnFailed(evento -> {
            establecerCopiaEnCurso(false);
            mostrarError("No se pudo copiar la imagen seleccionada.", botonElegirImagen);
        });

        Thread hilo = new Thread(tareaCopia, "copia-portada");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void persistirObra(
            ArtworkType tipo,
            String titulo,
            String rutaImagen,
            List<Category> categorias,
            List<Franchise> franquicias,
            Integer duracion,
            Integer temporadas,
            Integer episodios,
            Integer paginas,
            Integer capitulos,
            List<BookFormat> formatos) {
        Integer id = obraExistente != null ? obraExistente.getArtworkId() : null;
        Float duracionFloat = duracion != null ? duracion.floatValue() : null;

        Artwork obra = switch (tipo) {
            case FILM -> {
                List<WhereToSee> dondeVer = (obraExistente instanceof Film f && f.getWhereToSee() != null)
                        ? f.getWhereToSee()
                        : List.of();
                yield new Film(id, titulo, rutaImagen, categorias, franquicias, duracionFloat, dondeVer);
            }
            case SERIE -> {
                List<WhereToSee> dondeVer = (obraExistente instanceof Serie s && s.getWhereToSee() != null)
                        ? s.getWhereToSee()
                        : List.of();
                yield new Serie(id, titulo, rutaImagen, categorias, franquicias,
                        duracionFloat, dondeVer, temporadas, episodios);
            }
            case VIDEOGAME -> {
                List<GamePlatform> plataformas = (obraExistente instanceof Videogame v && v.getPlatform() != null)
                        ? v.getPlatform()
                        : List.of();
                yield new Videogame(id, titulo, rutaImagen, categorias, franquicias, duracionFloat, plataformas);
            }
            case BOOK -> new Book(id, titulo, rutaImagen, categorias, franquicias, paginas, capitulos, formatos);
        };

        obraGuardada = artworkService.save(obra);
        close();
    }

    private Optional<Integer> leerEnteroPositivo(TextField campo, String mensajeError) {
        String raw = campo.getText();
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            int valor = Integer.parseInt(raw.trim());
            if (valor <= 0) {
                mostrarError(mensajeError, campo);
                return null;
            }
            return Optional.of(valor);
        } catch (NumberFormatException ex) {
            mostrarError(mensajeError, campo);
            return null;
        }
    }

    private List<BookFormat> leerFormatosSeleccionados() {
        List<BookFormat> formatos = new ArrayList<>();
        if (casillaPapel.isSelected()) {
            formatos.add(BookFormat.PAPER);
        }
        if (casillaDigital.isSelected()) {
            formatos.add(BookFormat.DIGITAL);
        }
        if (casillaAudiolibro.isSelected()) {
            formatos.add(BookFormat.AUDIOBOOK);
        }
        return formatos;
    }

    private String construirNombreDestino(String nombreOriginal) {
        int punto = nombreOriginal.lastIndexOf('.');
        String base = punto > 0 ? nombreOriginal.substring(0, punto) : nombreOriginal;
        String extension = punto >= 0 ? nombreOriginal.substring(punto).toLowerCase(Locale.ROOT) : "";
        String baseSaneada = base.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (baseSaneada.isBlank()) {
            baseSaneada = "portada";
        }
        String prefijo = UUID.randomUUID().toString().substring(0, 8);
        return prefijo + "-" + baseSaneada + extension;
    }

    private void establecerCopiaEnCurso(boolean enCurso) {
        copiaEnCurso = enCurso;
        botonGuardar.setDisable(enCurso);
        botonCancelar.setDisable(enCurso);
        botonElegirImagen.setDisable(enCurso);
    }

    private void mostrarError(String mensaje, javafx.scene.Node enfocar) {
        etiquetaError.setText(mensaje);
        etiquetaError.setVisible(true);
        etiquetaError.setManaged(true);
        if (enfocar != null) {
            enfocar.requestFocus();
        }
        if (isShowing()) {
            sizeToScene();
        }
    }

    private void ocultarError() {
        etiquetaError.setText("");
        etiquetaError.setVisible(false);
        etiquetaError.setManaged(false);
    }

    private void cargarEstilos(Scene scene, Window owner, VBox raiz) {
        URL urlEstilos = ArtworkFormDialog.class.getResource(RUTA_ESTILOS);
        if (urlEstilos != null) {
            scene.getStylesheets().add(urlEstilos.toExternalForm());
        }
        if (owner != null
                && owner.getScene() != null
                && owner.getScene().getRoot().getStyleClass().contains("tema-oscuro")) {
            raiz.getStyleClass().add("tema-oscuro");
        }
    }
}
