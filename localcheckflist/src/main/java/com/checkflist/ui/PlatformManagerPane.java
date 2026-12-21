package com.checkflist.ui;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.checkflist.service.CoverSearchService;

import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Panel lateral integrado a la derecha del formulario de obra para filtrar,
 * añadir, eliminar y gestionar las imágenes/logotipos de las plataformas
 * ({@code WhereToSee} o {@code GamePlatform}).
 */
public class PlatformManagerPane extends VBox {

    private static final double ANCHO_PANEL = 360;
    private static final Path CARPETA_ICONOS = Path.of("covers", "platforms");

    private final CoverSearchService coverSearchService;

    private final Label tituloPanel = new Label();
    private final Button botonCerrar = new Button("Cerrar");
    private final TextField campoFiltro = new TextField();
    private final Button botonAnadir = new Button("Añadir");
    private final Label etiquetaEstado = new Label();
    private final VBox listaFilas = new VBox(8);

    private Supplier<List<PlatformBadge.Item>> listProvider;
    private BiConsumer<String, String> saver;
    private Predicate<String> deleter;
    private Runnable onCatalogChanged;
    private Consumer<String> onDeleted;

    private boolean ocupado;

    /** Crea el panel lateral gestor de plataformas, inicialmente oculto. */
    public PlatformManagerPane(CoverSearchService coverSearchService) {
        super(12);
        this.coverSearchService = Objects.requireNonNull(coverSearchService, "El servicio de descarga es obligatorio");

        getStyleClass().add("panel-gestor-plataformas");
        setMinWidth(ANCHO_PANEL);
        setPrefWidth(ANCHO_PANEL);
        setMaxWidth(ANCHO_PANEL);
        setVisible(false);
        setManaged(false);

        construirEstructura();
    }

    private void construirEstructura() {
        tituloPanel.getStyleClass().add("subtitulo-seccion");
        tituloPanel.setTextOverrun(OverrunStyle.ELLIPSIS);
        tituloPanel.setMinWidth(0);

        Region espaciador = new Region();
        HBox.setHgrow(espaciador, Priority.ALWAYS);

        botonCerrar.setMinWidth(Region.USE_PREF_SIZE);
        botonCerrar.setAccessibleText("Cerrar panel de plataformas");
        botonCerrar.setOnAction(evento -> cerrar());

        HBox cabecera = new HBox(8, tituloPanel, espaciador, botonCerrar);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        campoFiltro.setAccessibleText("Filtrar o añadir plataforma");
        HBox.setHgrow(campoFiltro, Priority.ALWAYS);
        campoFiltro.textProperty().addListener((obs, anterior, nuevo) -> recargarLista());
        campoFiltro.setOnAction(evento -> anadirPlataforma());

        botonAnadir.getStyleClass().add("boton-principal");
        botonAnadir.setMinWidth(Region.USE_PREF_SIZE);
        botonAnadir.setOnAction(evento -> anadirPlataforma());

        HBox filaFiltro = new HBox(8, campoFiltro, botonAnadir);
        filaFiltro.setAlignment(Pos.CENTER_LEFT);

        etiquetaEstado.setWrapText(true);
        etiquetaEstado.getStyleClass().add("texto-atenuado");
        etiquetaEstado.setText("Filtra la lista o escribe un nombre nuevo para añadirlo.");

        ScrollPane scroll = new ScrollPane(listaFilas);
        scroll.setFitToWidth(true);
        scroll.setFocusTraversable(false);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("scroll-panel-filtros");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        getChildren().addAll(cabecera, filaFiltro, etiquetaEstado, scroll);
    }

    /** Abre el panel configurado para un catálogo concreto (streaming o videojuegos). */
    public void open(
            String title,
            String prompt,
            Supplier<List<PlatformBadge.Item>> listProvider,
            BiConsumer<String, String> saver,
            Predicate<String> deleter,
            Runnable onCatalogChanged,
            Consumer<String> onDeleted) {
        if (ocupado) {
            return;
        }
        this.listProvider = Objects.requireNonNull(listProvider, "El proveedor de plataformas es obligatorio");
        this.saver = Objects.requireNonNull(saver, "La función de guardado es obligatoria");
        this.deleter = Objects.requireNonNull(deleter, "La función de borrado es obligatoria");
        this.onCatalogChanged = onCatalogChanged;
        this.onDeleted = onDeleted;

        tituloPanel.setText(title);
        campoFiltro.setPromptText(prompt);
        campoFiltro.clear();
        mostrarEstado("Filtra la lista o escribe un nombre nuevo para añadirlo.", false);

        setVisible(true);
        setManaged(true);
        recargarLista();
        campoFiltro.requestFocus();
    }

    /** Cierra el panel si no hay ninguna operación de archivo o red en curso. */
    public void cerrar() {
        if (ocupado) {
            return;
        }
        setVisible(false);
        setManaged(false);
    }

    /** Indica si el panel gestor está visible actualmente. */
    public boolean estaAbierto() {
        return isVisible();
    }

    /** Indica si hay una copia o descarga de icono en curso. */
    public boolean estaOcupado() {
        return ocupado;
    }

    private void anadirPlataforma() {
        if (ocupado || saver == null || listProvider == null) {
            return;
        }
        String raw = campoFiltro.getText();
        if (raw == null || raw.isBlank()) {
            mostrarEstado("Escribe el nombre de la plataforma antes de añadirla.", true);
            campoFiltro.requestFocus();
            return;
        }
        String limpio = raw.trim();
        saver.accept(limpio, findExistingImage(limpio));
        campoFiltro.clear();
        mostrarEstado("Plataforma «" + limpio + "» lista.", false);
        notificarCambio();
        recargarLista();
    }

    private String findExistingImage(String name) {
        String key = normalizar(name);
        for (PlatformBadge.Item item : listProvider.get()) {
            if (item.name() != null && normalizar(item.name()).equals(key)) {
                return item.image();
            }
        }
        return null;
    }

    private void recargarLista() {
        if (listProvider == null) {
            listaFilas.getChildren().clear();
            return;
        }
        String filtro = normalizar(campoFiltro.getText());
        List<PlatformBadge.Item> filtradas = listProvider.get().stream()
                .filter(item -> item != null && item.name() != null)
                .filter(item -> filtro.isEmpty() || normalizar(item.name()).contains(filtro))
                .toList();

        listaFilas.getChildren().clear();
        if (filtradas.isEmpty()) {
            Label vacio = new Label(filtro.isEmpty()
                    ? "Todavía no hay plataformas registradas."
                    : "No hay coincidencias. Pulsa «Añadir» para crear «" + campoFiltro.getText().trim() + "».");
            vacio.getStyleClass().add("texto-atenuado");
            vacio.setWrapText(true);
            listaFilas.getChildren().add(vacio);
            return;
        }

        for (PlatformBadge.Item entry : filtradas) {
            listaFilas.getChildren().add(crearFilaPlataforma(entry));
        }
    }

    private VBox crearFilaPlataforma(PlatformBadge.Item entry) {
        StackPane vistaPrevia = PlatformBadge.createIcon(entry.name(), entry.image(), 26);

        Label nombre = new Label(entry.name());
        nombre.getStyleClass().add("etiqueta-campo");
        nombre.setTextOverrun(OverrunStyle.ELLIPSIS);

        boolean tieneImagen = entry.image() != null && !entry.image().isBlank();
        Label detalle = new Label(tieneImagen ? nombreArchivoSeguro(entry.image()) : "Emblema automático");
        detalle.getStyleClass().add("tarjeta-fecha");
        detalle.setTextOverrun(OverrunStyle.ELLIPSIS);

        VBox columnaInfo = new VBox(1, nombre, detalle);
        columnaInfo.setAlignment(Pos.CENTER_LEFT);
        columnaInfo.setMinWidth(0);
        HBox.setHgrow(columnaInfo, Priority.ALWAYS);

        Button botonEliminar = new Button("Eliminar");
        botonEliminar.getStyleClass().add("boton-peligro");
        botonEliminar.setMinWidth(Region.USE_PREF_SIZE);
        botonEliminar.setAccessibleText("Eliminar plataforma " + entry.name());
        botonEliminar.setOnAction(evento -> eliminarPlataforma(entry.name()));

        HBox filaSuperior = new HBox(10, vistaPrevia, columnaInfo, botonEliminar);
        filaSuperior.setAlignment(Pos.CENTER_LEFT);

        Button botonArchivo = new Button("Archivo…");
        botonArchivo.setAccessibleText("Elegir imagen local para " + entry.name());
        botonArchivo.setOnAction(evento -> elegirArchivo(entry.name()));

        Button botonUrl = new Button("URL…");
        botonUrl.setAccessibleText("Descargar imagen desde URL para " + entry.name());
        botonUrl.setOnAction(evento -> pedirYDescargarUrl(entry.name()));

        Button botonQuitar = new Button("Quitar imagen");
        botonQuitar.setDisable(!tieneImagen);
        botonQuitar.setAccessibleText("Quitar imagen de " + entry.name());
        botonQuitar.setOnAction(evento -> {
            if (ocupado) {
                return;
            }
            saver.accept(entry.name(), null);
            mostrarEstado("Imagen quitada de «" + entry.name() + "».", false);
            notificarCambio();
            recargarLista();
        });

        HBox filaAcciones = new HBox(6, botonArchivo, botonUrl, botonQuitar);
        filaAcciones.setAlignment(Pos.CENTER_LEFT);

        VBox tarjeta = new VBox(8, filaSuperior, filaAcciones);
        tarjeta.getStyleClass().add("fila-gestor-plataforma");
        return tarjeta;
    }

    private void eliminarPlataforma(String nombrePlataforma) {
        if (ocupado || deleter == null) {
            return;
        }
        boolean borrada = deleter.test(nombrePlataforma);
        if (borrada) {
            if (onDeleted != null) {
                onDeleted.accept(nombrePlataforma);
            }
            notificarCambio();
            mostrarEstado("Plataforma «" + nombrePlataforma + "» eliminada.", false);
            recargarLista();
        }
    }

    private void elegirArchivo(String nombrePlataforma) {
        if (ocupado) {
            return;
        }
        FileChooser selector = new FileChooser();
        selector.setTitle("Elegir imagen para " + nombrePlataforma);
        selector.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(
                        "Imágenes (*.png, *.jpg, *.jpeg, *.gif, *.webp)",
                        "*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp"));
        File seleccionado = selector.showOpenDialog(obtenerVentana());
        if (seleccionado == null) {
            return;
        }

        establecerOcupado(true);
        mostrarEstado("Copiando imagen para «" + nombrePlataforma + "»…", false);

        Task<String> tarea = new Task<>() {
            @Override
            protected String call() throws IOException {
                Files.createDirectories(CARPETA_ICONOS);
                String destinoNombre = construirNombreDestino(nombrePlataforma, seleccionado.getName());
                Path destino = CARPETA_ICONOS.resolve(destinoNombre);
                Files.copy(seleccionado.toPath(), destino, StandardCopyOption.REPLACE_EXISTING);
                return destino.toString();
            }
        };

        tarea.setOnSucceeded(evento -> {
            establecerOcupado(false);
            saver.accept(nombrePlataforma, tarea.getValue());
            mostrarEstado("Imagen actualizada para «" + nombrePlataforma + "».", false);
            notificarCambio();
            recargarLista();
        });
        tarea.setOnFailed(evento -> {
            establecerOcupado(false);
            mostrarEstado("No se pudo copiar la imagen seleccionada.", true);
        });

        Thread hilo = new Thread(tarea, "copia-icono-plataforma");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void pedirYDescargarUrl(String nombrePlataforma) {
        if (ocupado) {
            return;
        }
        Optional<String> urlOpt = solicitarUrl(nombrePlataforma);
        if (urlOpt.isEmpty()) {
            return;
        }
        String url = urlOpt.get();

        establecerOcupado(true);
        mostrarEstado("Descargando imagen para «" + nombrePlataforma + "»…", false);

        Task<String> tarea = new Task<>() {
            @Override
            protected String call() throws Exception {
                return coverSearchService.downloadToFolder(url, null, nombrePlataforma, CARPETA_ICONOS);
            }
        };

        tarea.setOnSucceeded(evento -> {
            establecerOcupado(false);
            saver.accept(nombrePlataforma, tarea.getValue());
            mostrarEstado("Imagen descargada para «" + nombrePlataforma + "».", false);
            notificarCambio();
            recargarLista();
        });
        tarea.setOnFailed(evento -> {
            establecerOcupado(false);
            mostrarEstado("No se pudo descargar la imagen desde esa URL.", true);
        });

        Thread hilo = new Thread(tarea, "descarga-icono-plataforma");
        hilo.setDaemon(true);
        hilo.start();
    }

    private Optional<String> solicitarUrl(String nombrePlataforma) {
        Stage dialogo = new Stage();
        dialogo.initModality(Modality.APPLICATION_MODAL);
        Window owner = obtenerVentana();
        if (owner != null) {
            dialogo.initOwner(owner);
        }
        dialogo.setTitle("Imagen desde URL");
        dialogo.setResizable(false);

        Label titulo = new Label("Enlace de imagen para " + nombrePlataforma);
        titulo.getStyleClass().add("etiqueta-campo");

        TextField campoUrl = new TextField();
        campoUrl.setPromptText("https://ejemplo.com/logo.png");
        campoUrl.setAccessibleText("URL directa de la imagen");

        Label error = new Label();
        error.getStyleClass().add("mensaje-error");
        error.setVisible(false);
        error.setManaged(false);

        String[] resultado = new String[1];

        Button botonCancelar = new Button("Cancelar");
        botonCancelar.setCancelButton(true);
        botonCancelar.setOnAction(evento -> dialogo.close());

        Button botonAceptar = new Button("Descargar");
        botonAceptar.getStyleClass().add("boton-principal");
        botonAceptar.setDefaultButton(true);
        botonAceptar.setOnAction(evento -> {
            String raw = campoUrl.getText();
            String limpia = raw == null ? "" : raw.trim();
            if (!(limpia.startsWith("http://") || limpia.startsWith("https://"))) {
                error.setText("Introduce una URL válida que empiece por http:// o https://.");
                error.setVisible(true);
                error.setManaged(true);
                campoUrl.requestFocus();
                return;
            }
            resultado[0] = limpia;
            dialogo.close();
        });

        HBox botones = new HBox(8, botonCancelar, botonAceptar);
        botones.setAlignment(Pos.CENTER_RIGHT);

        VBox contenedor = new VBox(10, titulo, campoUrl, error, botones);
        contenedor.getStyleClass().add("modal-contenedor");

        Scene scene = new Scene(contenedor, 440, 150);
        ThemeManager.apply(scene, dialogo);
        dialogo.setScene(scene);
        dialogo.showAndWait();

        return Optional.ofNullable(resultado[0]);
    }

    private void notificarCambio() {
        if (onCatalogChanged != null) {
            onCatalogChanged.run();
        }
    }

    private void establecerOcupado(boolean valor) {
        ocupado = valor;
        botonAnadir.setDisable(valor);
        botonCerrar.setDisable(valor);
        campoFiltro.setDisable(valor);
        listaFilas.setDisable(valor);
    }

    private void mostrarEstado(String mensaje, boolean esError) {
        etiquetaEstado.setText(mensaje);
        etiquetaEstado.getStyleClass().removeAll("texto-atenuado", "mensaje-error");
        etiquetaEstado.getStyleClass().add(esError ? "mensaje-error" : "texto-atenuado");
    }

    private Window obtenerVentana() {
        return getScene() != null ? getScene().getWindow() : null;
    }

    private String nombreArchivoSeguro(String imagePath) {
        try {
            if (imagePath.startsWith("http://") || imagePath.startsWith("https://")) {
                return "Enlace web";
            }
            return Path.of(imagePath).getFileName().toString();
        } catch (RuntimeException ex) {
            return "Imagen asignada";
        }
    }

    private String construirNombreDestino(String nombrePlataforma, String nombreOriginal) {
        int punto = nombreOriginal.lastIndexOf('.');
        String extension = punto >= 0 ? nombreOriginal.substring(punto).toLowerCase(Locale.ROOT) : "";
        String slug = nombrePlataforma.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.isEmpty()) {
            slug = "plataforma";
        }
        if (slug.length() > 30) {
            slug = slug.substring(0, 30);
        }
        String prefijo = UUID.randomUUID().toString().substring(0, 8);
        return prefijo + "-" + slug + extension;
    }

    private static String normalizar(String texto) {
        return texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
    }
}
