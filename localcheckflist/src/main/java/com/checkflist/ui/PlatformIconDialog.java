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
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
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
 * Diálogo modal para gestionar las plataformas registradas (streaming o
 * videojuegos) y asignar o quitar su imagen/logotipo mediante archivo local o
 * enlace directo, guardándolas en {@code covers/platforms/}.
 */
public final class PlatformIconDialog extends Stage {

    /** Entrada genérica de plataforma con nombre y ruta/URL de imagen opcional. */
    public record Entry(String name, String image) {
    }

    private static final Path CARPETA_ICONOS = Path.of("covers", "platforms");

    private final Supplier<List<Entry>> listProvider;
    private final BiConsumer<String, String> saver;
    private final CoverSearchService coverSearchService;

    private final TextField campoNueva = new TextField();
    private final Button botonAnadir = new Button("Añadir");
    private final Label etiquetaEstado = new Label();
    private final VBox listaFilas = new VBox(8);
    private final Button botonCerrar = new Button("Cerrar");

    private boolean ocupado;

    /**
     * Crea el gestor modal de iconos de plataformas.
     *
     * @param owner ventana propietaria
     * @param title título de la ventana
     * @param prompt placeholder del campo para crear una plataforma nueva
     * @param listProvider proveedor de plataformas actuales
     * @param saver función para guardar {@code (nombre, rutaImagen)}
     * @param coverSearchService servicio para descargar imágenes desde URL
     */
    public PlatformIconDialog(
            Window owner,
            String title,
            String prompt,
            Supplier<List<Entry>> listProvider,
            BiConsumer<String, String> saver,
            CoverSearchService coverSearchService) {
        this.listProvider = Objects.requireNonNull(listProvider, "El proveedor de plataformas es obligatorio");
        this.saver = Objects.requireNonNull(saver, "La función de guardado es obligatoria");
        this.coverSearchService = Objects.requireNonNull(coverSearchService, "El servicio de descarga es obligatorio");

        initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            initOwner(owner);
        }
        setTitle(title);
        setMinWidth(520);
        setMinHeight(400);

        BorderPane raiz = construirEstructura(title, prompt);
        Scene scene = new Scene(raiz, 640, 500);
        ThemeManager.apply(scene, this);

        scene.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ESCAPE) {
                evento.consume();
                if (!ocupado) {
                    close();
                }
            }
        });
        setOnCloseRequest(evento -> {
            if (ocupado) {
                evento.consume();
            }
        });

        setScene(scene);
        recargarLista();
    }

    private BorderPane construirEstructura(String title, String prompt) {
        Label encabezado = new Label(title);
        encabezado.getStyleClass().add("titulo-modal");

        campoNueva.setPromptText(prompt);
        campoNueva.setAccessibleText(prompt);
        HBox.setHgrow(campoNueva, Priority.ALWAYS);
        campoNueva.setOnAction(evento -> anadirPlataforma());

        botonAnadir.getStyleClass().add("boton-principal");
        botonAnadir.setOnAction(evento -> anadirPlataforma());

        HBox filaAlta = new HBox(8, campoNueva, botonAnadir);
        filaAlta.setAlignment(Pos.CENTER_LEFT);

        etiquetaEstado.setWrapText(true);
        etiquetaEstado.getStyleClass().add("texto-atenuado");
        etiquetaEstado.setText("Asigna una imagen local o una URL a cada plataforma. Si no tiene imagen, se muestra su emblema.");

        VBox cabecera = new VBox(10, encabezado, filaAlta, etiquetaEstado);
        cabecera.getStyleClass().add("modal-contenedor");

        listaFilas.getStyleClass().add("cuadricula-portadas-web");

        ScrollPane scroll = new ScrollPane(listaFilas);
        scroll.setFitToWidth(true);
        scroll.setFocusTraversable(false);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.getStyleClass().add("zona-desplazamiento");

        botonCerrar.setCancelButton(true);
        botonCerrar.setOnAction(evento -> {
            if (!ocupado) {
                close();
            }
        });

        HBox pie = new HBox(botonCerrar);
        pie.setAlignment(Pos.CENTER_RIGHT);
        pie.getStyleClass().add("ficha-pie");

        BorderPane raiz = new BorderPane();
        raiz.setTop(cabecera);
        raiz.setCenter(scroll);
        raiz.setBottom(pie);
        return raiz;
    }

    private void anadirPlataforma() {
        if (ocupado) {
            return;
        }
        String nombre = campoNueva.getText();
        if (nombre == null || nombre.isBlank()) {
            mostrarEstado("Escribe el nombre de la plataforma antes de añadirla.", true);
            campoNueva.requestFocus();
            return;
        }
        String limpio = nombre.trim();
        saver.accept(limpio, findExistingImage(limpio));
        campoNueva.clear();
        mostrarEstado("Plataforma «" + limpio + "» lista. Ya puedes asignarle una imagen.", false);
        recargarLista();
    }

    private String findExistingImage(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        for (Entry entry : listProvider.get()) {
            if (entry.name() != null && entry.name().trim().toLowerCase(Locale.ROOT).equals(key)) {
                return entry.image();
            }
        }
        return null;
    }

    private void recargarLista() {
        List<Entry> entradas = listProvider.get();
        listaFilas.getChildren().clear();
        if (entradas.isEmpty()) {
            Label vacio = new Label("Todavía no hay plataformas registradas.");
            vacio.getStyleClass().add("texto-atenuado");
            listaFilas.getChildren().add(vacio);
            return;
        }
        for (Entry entry : entradas) {
            listaFilas.getChildren().add(crearFilaPlataforma(entry));
        }
    }

    private HBox crearFilaPlataforma(Entry entry) {
        StackPane vistaPrevia = PlatformBadge.createIcon(entry.name(), entry.image(), 28);

        Label nombre = new Label(entry.name());
        nombre.getStyleClass().add("etiqueta-campo");
        nombre.setTextOverrun(OverrunStyle.ELLIPSIS);

        boolean tieneImagen = entry.image() != null && !entry.image().isBlank();
        String textoDetalle = tieneImagen ? nombreArchivoSeguro(entry.image()) : "Emblema automático";
        Label detalle = new Label(textoDetalle);
        detalle.getStyleClass().add("tarjeta-fecha");
        detalle.setTextOverrun(OverrunStyle.ELLIPSIS);

        VBox columnaInfo = new VBox(2, nombre, detalle);
        columnaInfo.setAlignment(Pos.CENTER_LEFT);
        columnaInfo.setMinWidth(0);
        HBox.setHgrow(columnaInfo, Priority.ALWAYS);

        Button botonArchivo = new Button("Elegir archivo…");
        botonArchivo.setAccessibleText("Elegir imagen local para " + entry.name());
        botonArchivo.setOnAction(evento -> elegirArchivo(entry.name()));

        Button botonUrl = new Button("Desde URL…");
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
            recargarLista();
        });

        HBox acciones = new HBox(6, botonArchivo, botonUrl, botonQuitar);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        acciones.setMinWidth(Region.USE_PREF_SIZE);

        HBox fila = new HBox(12, vistaPrevia, columnaInfo, acciones);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("fila-gestor-plataforma");
        return fila;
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
        File seleccionado = selector.showOpenDialog(this);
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
        dialogo.initOwner(this);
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

    private void establecerOcupado(boolean valor) {
        ocupado = valor;
        botonAnadir.setDisable(valor);
        botonCerrar.setDisable(valor);
        listaFilas.setDisable(valor);
    }

    private void mostrarEstado(String mensaje, boolean esError) {
        etiquetaEstado.setText(mensaje);
        etiquetaEstado.getStyleClass().removeAll("texto-atenuado", "mensaje-error");
        etiquetaEstado.getStyleClass().add(esError ? "mensaje-error" : "texto-atenuado");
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
}
