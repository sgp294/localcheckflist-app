# LocalCheckflist

Aplicación de escritorio local en **Java 22**, **JavaFX 24** y **SQLite** para llevar el seguimiento de películas, series, videojuegos y libros consumidos o pendientes.

## Funcionalidades principales

- **Catálogo de 4 tipos de obra:** películas (`FILM`), series (`SERIE`), videojuegos (`VIDEOGAME`) y libros (`BOOK`), cada uno con sus atributos específicos (duración, temporadas/episodios, páginas/capítulos, formatos, plataformas o servicios de streaming).
- **Múltiples registros por obra:** seguimiento de cada consumo con estado (`Pendiente`, `En curso`, `Terminado`), fechas parciales (`AAAA`, `AAAA-MM`, `AAAA-MM-DD` o sin fecha), valoración de 1 a 10 y reseña personal. Impide crear un segundo registro activo pendiente/en curso y cuenta cuántas veces se ha completado cada obra.
- **Búsqueda y filtros en vivo:** búsqueda instantánea por título y panel lateral de filtros por tipo, categoría, franquicia, plataforma/dónde ver, año y mes. El historial se puede ordenar (más recientes o más antiguos) y agrupar por mes, año o sin agrupar.
- **Gestión de catálogo dedicada («Catálogo»):** vista accesible desde la barra superior para gestionar obras (con filtro por tipo y búsqueda), categorías, franquicias, servicios de streaming y plataformas (alta, renombrado con validación sin distinguir mayúsculas, iconos propios y borrado con confirmación).
- **Copias de seguridad y datos:** exportación y restauración en `.zip` (`checkflist.db` + `covers/`) y restablecimiento completo de la base de datos desde Ajustes.
- **Portadas locales y búsqueda web:** selección de archivos locales o búsqueda en APIs públicas sin clave (IMDb, iTunes, TVMaze, Steam, Open Library, Google Books y Wikipedia como último recurso). Limpieza automática de portadas e iconos locales huérfanos cuando dejan de estar referenciados.
- **Personalización:** tema claro, oscuro o del sistema, paletas de colores configurables (color primario, color secundario, fondo y estrellas) y un hueco persistente **«Mi tema»** para guardar la configuración personalizada desde Ajustes.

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

En una base de datos nueva, la aplicación arranca completamente vacía (sin obras ni plataformas precargadas).

## Empaquetado distribuible

Desde `localcheckflist/` puedes generar una imagen de ejecución autónoma con `jlink` (no requiere tener un JDK instalado para ejecutarla):

```bash
mvn javafx:jlink
```

Esto genera:
- **`target/localcheckflist/`**: imagen de runtime con lanzador en `bin/localcheckflist.bat` (Windows) o `bin/localcheckflist` (Linux/macOS), incluyendo las opciones `--enable-native-access`, soporte HTTPS y SQLite (`org.xerial.sqlitejdbc`).
- **`target/localcheckflist.zip`**: versión comprimida lista para distribuir.

La aplicación siempre carga y guarda `checkflist.db` y `covers/` en `~/.localcheckflist/`, independientemente del directorio desde el que se lance.

Para crear un instalador o ejecutable nativo con `jpackage` a partir de la imagen generada:

```bash
jpackage --name LocalCheckflist \
  --app-version 1.0.0 \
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

Por defecto los datos se guardan en `~/.localcheckflist/`, pero puedes cambiar la carpeta (con migración opcional de base de datos y portadas) desde **Ajustes → Datos y copias de seguridad**:

- **Base de datos SQLite:** `~/.localcheckflist/checkflist.db` (o en la carpeta configurada)
- **Portadas de obras:** `~/.localcheckflist/covers/`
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
│   ├── db/                         # Conexión SQLite, migraciones y DAOs
│   ├── service/                    # Servicios de negocio, PersistenceException, portadas locales y búsqueda web
│   └── ui/                         # Vistas, controlador principal, preferencias, temas y formateo
├── src/main/resources/
│   ├── db/schema.sql               # Esquema SQLite e índice idx_review_artwork_id
│   └── ui/                         # Estilos centralizados (styles.css) e icono (app-icon.png)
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
