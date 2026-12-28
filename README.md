# LocalCheckflist (v1.2.0)

Aplicación de escritorio local en **Java 22**, **JavaFX 24** y **SQLite** para llevar el seguimiento de películas, series, videojuegos y libros consumidos o pendientes, con paridad funcional y compatibilidad bidireccional de copias `.zip` con la versión móvil **v1.2.0**.

## Funcionalidades principales

- **Catálogo de 4 tipos de obra:** películas (`FILM`), series (`SERIE`), videojuegos (`VIDEOGAME`, duración en **horas**) y libros (`BOOK`), cada uno con sus atributos específicos.
- **Registros flexibles por sesión (`Review`):** plataforma de videojuegos, servicio de streaming o formato de libro (**Físico**, Digital, Audiolibro) ligados a cada registro (`1:0..1`), etiqueta de **temporadas vistas / DLCs** (`part_label`), reglas contextuales según estado (`Pendiente`, `En curso`, `Terminado`), autorelleno inteligente de fechas, bloqueo de segundo registro activo al crear o editar, rangos `inicio – fin`, valoración `1–10` y reseña personal.
- **Secciones plegables, búsqueda y filtros avanzados:** `En curso` y `Pendientes` plegables, grupos de mes/año en `Historial`, ordenación rápida (`Fecha ↓/↑`, `Mejor nota`, `A–Z`), filtro por valoración y formato de libro, solapamiento de intervalos de fechas, opciones contextuales, contador numérico y chips extraíbles.
- **Rendimiento para bibliotecas grandes:** consultas SQL *bulk* (sin N+1), caché `SoftReference` de portadas e iconos escalados con carga asíncrona, descarga perezosa al plegar secciones, renderizado incremental (`Mostrar más` / scroll automático) y *debounce* en buscadores.
- **Visibilidad configurable («Funciones»):** 13 interruptores no destructivos en **Ajustes → Funciones** para ocultar apartados opcionales de obras y registros sin borrar datos.
- **Optimización de imágenes y copias `.zip` seguras:** compresión/redimensionado automático y en lote (`ImageOptimizer` usando `java.desktop`, sin dependencias externas), rutas relativas portables `covers/...` con `/`, límite de extracción de **512 MB** en restauración `.zip`, resumen de espacio y sección **«Acerca de»** (`v1.2.0`).
- **Gestión dedicada de catálogo («Catálogo»):** contadores por sección en tiempo real, acceso a `DetailView` desde **Catálogo → Obras**, prerrellenado desde la búsqueda, validación `COLLATE NOCASE` e iconos propios.
- **Estilo visual 2025–2026 personalizable:** barra superior limpia compatible con `Iconos`, `Iconos y texto` y `Solo texto`, temas `Automático` / `Claro` / `Oscuro`, 4 paletas refinadas (`Amarillo`, `Azul`, `Verde`, `Morado`) + **«Mi tema»** con **5 colores editables** (incluyendo el color de etiquetas de temporadas/DLCs).
- **Portadas locales y búsqueda web:** selección local, URL directa o búsqueda en APIs públicas sin clave (IMDb, iTunes, TVMaze, Steam, Open Library, Google Books y Wikipedia como último recurso), con limpieza automática de archivos huérfanos y temporales.

## Requisitos

- **Java 22** o superior
- **Maven** (3.9+ recomendado)

## Ejecución y pruebas

Todos los comandos Maven se ejecutan desde el directorio `localcheckflist/`:

```bash
cd localcheckflist

# Compilar
mvn compile

# Ejecutar la aplicación
mvn javafx:run

# Ejecutar la suite de pruebas (JUnit 5 sobre SQLite temporal)
mvn test
```

En una base de datos nueva, la aplicación arranca completamente vacía (sin obras ni plataformas precargadas). Las bases de datos y copias `.zip` de **v1.1.0** se migran automáticamente a **v1.2.0** de forma idempotente.

## Empaquetado distribuible

Desde `localcheckflist/` puedes generar una imagen de ejecución autónoma con `jlink` (no requiere tener un JDK instalado para ejecutarla):

```bash
mvn javafx:jlink
```

Esto genera:
- **`target/localcheckflist/`**: imagen de runtime con lanzador en `bin/localcheckflist.bat` (Windows) o `bin/localcheckflist` (Linux/macOS), incluyendo los módulos necesarios (`java.desktop` para `ImageOptimizer`, soporte HTTPS, JavaFX y `org.xerial.sqlitejdbc`).
- **`target/localcheckflist.zip`**: versión comprimida lista para distribuir.

La aplicación siempre carga y guarda `checkflist.db` y `covers/` en `~/.localcheckflist/` (o en la carpeta personalizada configurada en Ajustes), independientemente del directorio desde el que se lance.

Para crear un instalador o ejecutable nativo con `jpackage` a partir de la imagen generada:

```bash
jpackage --name LocalCheckflist \
  --app-version 1.2.0 \
  --runtime-image target/localcheckflist \
  --module com.checkflist/com.checkflist.App \
  --java-options "--enable-native-access=javafx.graphics" \
  --java-options "--enable-native-access=com.checkflist" \
  --java-options "--enable-native-access=org.xerial.sqlitejdbc" \
  --icon src/main/resources/ui/app-icon.png \
  --dest target/installer
```

*(En Windows, `--icon` requiere convertir previamente `src/main/resources/ui/app-icon.png` a formato `.ico`.)*

## Ubicación de datos locales

Por defecto los datos se guardan en `~/.localcheckflist/`, pero puedes cambiar la carpeta (con migración opcional y normalización de rutas `covers/...`) desde **Ajustes → Datos y copias de seguridad**:

- **Base de datos SQLite:** `~/.localcheckflist/checkflist.db` (o en la carpeta configurada)
- **Portadas de obras:** `~/.localcheckflist/covers/` (referenciadas como `covers/...` con `/`)
- **Iconos de plataformas y servicios:** `~/.localcheckflist/covers/platforms/`
- **Preferencias de interfaz:** `java.util.prefs.Preferences`

Las pruebas automatizadas usan directorios temporales (`@TempDir`) y no modifican la base de datos ni las portadas del usuario.

## Atajos de teclado

| Atajo | Acción |
| :--- | :--- |
| `Ctrl+N` | Abrir el formulario de nuevo registro |
| `Ctrl+F` | Volver a la lista y enfocar el buscador |
| `Esc` | Cerrar el panel de filtros, el visor ampliado de portada, el buscador web, la subvista actual, Catálogo o Ajustes |

## Estructura del proyecto

```text
localcheckflist/
├── docs/                           # Diagramas PlantUML y SVG (base de datos y casos de uso)
├── src/main/java/com/checkflist/
│   ├── App.java                    # Punto de entrada JavaFX
│   ├── model/                      # Entidades de dominio (Artwork, ReviewRecord, etc.)
│   ├── db/                         # Conexión SQLite, migraciones v1.1.0→v1.2.0 y DAOs bulk
│   ├── service/                    # Servicios de negocio, ImageOptimizer, BackupService, CoverSearchService
│   └── ui/                         # Vistas, controlador, ToggleSwitch, RelationPickerPane, ThemeManager
├── src/main/resources/
│   ├── db/schema.sql               # Esquema SQLite v1.2.0 (11 tablas + idx_review_artwork_id)
│   └── ui/                         # Estilos centralizados 2025-2026 (styles.css) e icono (app-icon.png)
└── src/test/java/com/checkflist/   # Pruebas de integración (db, service) y unitarias (ui)
```

### Arquitectura por capas

- `ui` se comunica exclusivamente con `service` y `model`; nunca accede directamente a `db` ni a `java.sql`.
- Los errores de base de datos se encapsulan en `PersistenceException` y se presentan al usuario en español.

## Diagrama de base de datos

Fuente editable: [database.plantuml](localcheckflist/docs/database.plantuml).

![Diagrama de base de datos](localcheckflist/docs/database.svg)

## Diagrama de casos de uso

Fuente editable: [usecase.plantuml](localcheckflist/docs/usecase.plantuml).

![Diagrama de casos de uso](localcheckflist/docs/usecase.svg)
