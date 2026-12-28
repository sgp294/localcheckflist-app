package com.checkflist.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.checkflist.model.ArtworkType;
import com.checkflist.service.BackupService;
import com.checkflist.service.BackupService.DataDirectoryChangeResult;
import com.checkflist.service.BackupService.ImageOptimizationSummary;
import com.checkflist.service.BackupService.MaintenanceSummary;
import com.checkflist.service.BackupService.StorageSummary;
import com.checkflist.ui.AppPreferences.HistoryGrouping;
import com.checkflist.ui.AppPreferences.TypeTabDisplayMode;
import com.checkflist.ui.FeatureVisibilityConfig.Feature;
import com.checkflist.ui.SegmentedSelector.Option;
import com.checkflist.ui.ThemeManager.ColorPreset;
import com.checkflist.ui.ThemeManager.PaletteColors;
import com.checkflist.ui.ThemeManager.ThemeMode;

import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.SVGPath;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Master-detail settings view shown in the main workspace when the "Ajustes"
 * button in the top bar is toggled on.
 */
public class SettingsView extends BorderPane {

    private static final double OPTIONS_COLUMN_WIDTH = 270;
    private static final double SECTION_ICON_SIZE = 18;
    private static final String APP_VERSION = "v1.2.0";

    private static final String GEAR_ICON_SVG =
            "M 6.9 3.3 L 6.9 1.3 L 9.1 1.3 L 9.1 3.3 L 11.5 4.7 L 13.3 3.7 L 14.3 5.6 "
            + "L 12.6 6.6 L 12.6 9.4 L 14.3 10.4 L 13.3 12.3 L 11.5 11.3 L 9.1 12.7 "
            + "L 9.1 14.7 L 6.9 14.7 L 6.9 12.7 L 4.5 11.3 L 2.7 12.3 L 1.7 10.4 "
            + "L 3.4 9.4 L 3.4 6.6 L 1.7 5.6 L 2.7 3.7 L 4.5 4.7 Z "
            + "M 10.1 8 A 2.1 2.1 0 1 1 5.9 8 A 2.1 2.1 0 1 1 10.1 8 Z";

    private static final String SLIDERS_ICON_SVG =
            "M 2 4 L 14 4 M 2 8 L 14 8 M 2 12 L 14 12 "
            + "M 5.5 2.5 L 5.5 5.5 M 10.5 6.5 L 10.5 9.5 M 6.5 10.5 L 6.5 13.5";

    private static final String PALETTE_ICON_SVG =
            "M 8 1.5 A 6.5 6.5 0 0 0 8 14.5 C 9.1 14.5 9.5 13.8 9.5 13.1 "
            + "C 9.5 12.6 9.3 12.3 9.3 11.9 C 9.3 11.2 9.9 10.7 10.7 10.7 "
            + "L 12.1 10.7 A 2.4 2.4 0 0 0 14.5 8.3 C 14.5 4.4 11.6 1.5 8 1.5 Z "
            + "M 4.7 7.6 L 4.75 7.6 M 6.3 4.7 L 6.35 4.7 M 9.7 4.7 L 9.75 4.7 M 11.3 7.3 L 11.35 7.3";

    private static final String BACKUP_ICON_SVG =
            "M 2.5 4 A 5.5 1.9 0 1 1 13.5 4 A 5.5 1.9 0 1 1 2.5 4 Z "
            + "M 2.5 4 L 2.5 12 A 5.5 1.9 0 0 0 13.5 12 L 13.5 4 "
            + "M 2.5 8 A 5.5 1.9 0 0 0 13.5 8";

    private static final String KEYBOARD_ICON_SVG =
            "M 2.6 3.2 L 13.4 3.2 A 1.4 1.4 0 0 1 14.8 4.6 L 14.8 11.4 "
            + "A 1.4 1.4 0 0 1 13.4 12.8 L 2.6 12.8 A 1.4 1.4 0 0 1 1.2 11.4 "
            + "L 1.2 4.6 A 1.4 1.4 0 0 1 2.6 3.2 Z "
            + "M 3.8 6.2 L 4.3 6.2 M 6.4 6.2 L 6.9 6.2 M 9.1 6.2 L 9.6 6.2 M 11.7 6.2 L 12.2 6.2 "
            + "M 3.8 9.8 L 4.3 9.8 M 6.0 9.8 L 10.0 9.8 M 11.7 9.8 L 12.2 9.8";

    private static final String INFO_ICON_SVG =
            "M 8 1.5 A 6.5 6.5 0 1 1 7.99 1.5 Z "
            + "M 8 7.2 L 8 11.5 M 8 4.6 L 8 4.7";

    private enum Section {
        STARTUP_AND_LISTS("Inicio y listas", GEAR_ICON_SVG),
        FEATURES("Funciones", SLIDERS_ICON_SVG),
        APPEARANCE("Apariencia", PALETTE_ICON_SVG),
        DATA_AND_BACKUPS("Datos y copias de seguridad", BACKUP_ICON_SVG),
        SHORTCUTS("Atajos de teclado", KEYBOARD_ICON_SVG),
        ABOUT("Acerca de", INFO_ICON_SVG);

        private final String label;
        private final String iconSvg;

        Section(String label, String iconSvg) {
            this.label = label;
            this.iconSvg = iconSvg;
        }
    }

    private enum BackupStatus {
        INFO,
        SUCCESS,
        ERROR
    }

    private enum MigrationChoice {
        MIGRATE_AND_DELETE,
        MIGRATE_AND_KEEP,
        SWITCH_ONLY,
        CANCEL
    }

    private final Map<Section, Button> sectionButtons = new EnumMap<>(Section.class);
    private final Map<Section, VBox> sectionPanels = new EnumMap<>(Section.class);
    private final VBox sectionContainer = new VBox();
    private final ScrollPane contentScroll;
    private Section activeSection;

    private final SegmentedSelector<ThemeMode> themeSelector = new SegmentedSelector<>(List.of(
            new Option<>(ThemeMode.SYSTEM, "Automático", "Tema automático según el sistema"),
            new Option<>(ThemeMode.LIGHT, "Claro", "Tema claro"),
            new Option<>(ThemeMode.DARK, "Oscuro", "Tema oscuro")),
            ThemeManager.getMode());

    private final ColorPicker lightAccentPicker = new ColorPicker();
    private final ColorPicker lightBgPicker = new ColorPicker();
    private final ColorPicker lightSurfacePicker = new ColorPicker();
    private final ColorPicker lightStarsPicker = new ColorPicker();
    private final ColorPicker lightPartTagPicker = new ColorPicker();

    private final ColorPicker darkAccentPicker = new ColorPicker();
    private final ColorPicker darkBgPicker = new ColorPicker();
    private final ColorPicker darkSurfacePicker = new ColorPicker();
    private final ColorPicker darkStarsPicker = new ColorPicker();
    private final ColorPicker darkPartTagPicker = new ColorPicker();

    private Button customPresetButton;
    private Circle customPresetSwatch;
    private final Label themeStatusLabel = new Label();

    private final ComboBox<ArtworkType> defaultTabCombo = new ComboBox<>();

    private final SegmentedSelector<Boolean> defaultViewSelector = new SegmentedSelector<>(List.of(
            new Option<>(true, "Pendientes"),
            new Option<>(false, "Historial")),
            AppPreferences.isDefaultPending());

    private final SegmentedSelector<Boolean> historyOrderSelector = new SegmentedSelector<>(List.of(
            new Option<>(true, "Más recientes"),
            new Option<>(false, "Más antiguos")),
            AppPreferences.isHistoryNewestFirst());

    private final SegmentedSelector<HistoryGrouping> historyGroupingSelector = new SegmentedSelector<>(List.of(
            new Option<>(HistoryGrouping.NONE, "Sin separar", "Mostrar el historial sin separadores"),
            new Option<>(HistoryGrouping.MONTH, "Mes", "Separar el historial por mes"),
            new Option<>(HistoryGrouping.YEAR, "Año", "Separar el historial por año")),
            AppPreferences.getHistoryGrouping());

    private final SegmentedSelector<TypeTabDisplayMode> tabDisplayModeSelector = new SegmentedSelector<>(List.of(
            new Option<>(TypeTabDisplayMode.ICONS_ONLY, "Iconos", "Mostrar solo iconos en las pestañas de tipo"),
            new Option<>(TypeTabDisplayMode.ICONS_AND_TEXT, "Iconos y texto", "Mostrar iconos y texto en las pestañas de tipo"),
            new Option<>(TypeTabDisplayMode.TEXT_ONLY, "Solo texto", "Mostrar solo texto en las pestañas de tipo")),
            AppPreferences.getTypeTabDisplayMode());

    private final ToggleSwitch collapsePendingToggle = new ToggleSwitch();
    private final ToggleSwitch collapsePastHistoryToggle = new ToggleSwitch();

    private final Map<Feature, ToggleSwitch> featureToggles = new EnumMap<>(Feature.class);
    private final Button enableAllFeaturesButton = new Button("Activar todas");

    private final BackupService backupService = new BackupService();
    private final TextField dataDirField = new TextField();
    private final Button changeDataDirButton = new Button("Cambiar carpeta…");
    private final Button defaultDataDirButton = new Button("Usar ubicación por defecto");
    private final Label locationStatusLabel = new Label();
    private final Label coversStorageLabel = new Label("Calculando…");
    private final Button optimizeImagesButton = new Button("Optimizar imágenes guardadas");
    private final Button cleanMaintenanceButton = new Button("Limpiar huérfanas y compactar BD");
    private final Label optimizeStatusLabel = new Label();
    private final Button exportBackupButton = new Button("Exportar copia…");
    private final Button restoreBackupButton = new Button("Restaurar copia…");
    private final Button resetDatabaseButton = new Button("Restablecer base de datos…");
    private final Label backupStatusLabel = new Label();
    private final Label resetStatusLabel = new Label();

    private final Label aboutDataDirLabel = new Label();
    private final Label aboutDbSizeLabel = new Label("Calculando…");
    private final Label aboutCoversSizeLabel = new Label("Calculando…");
    private final Label aboutTotalSizeLabel = new Label("Calculando…");

    private Runnable onBack;
    private Runnable onHistoryOrderChanged;
    private Runnable onHistoryGroupingChanged;
    private Runnable onTabDisplayModeChanged;
    private Runnable onFeatureVisibilityChanged;
    private Runnable onDataRestored;
    private boolean syncing;
    private boolean backupInProgress;

    /** Builds the settings view with side navigation and content panel. */
    public SettingsView() {
        sectionPanels.put(Section.STARTUP_AND_LISTS, buildStartupAndListsSection());
        sectionPanels.put(Section.FEATURES, buildFeaturesSection());
        sectionPanels.put(Section.APPEARANCE, buildAppearanceSection());
        sectionPanels.put(Section.DATA_AND_BACKUPS, buildDataAndBackupsSection());
        sectionPanels.put(Section.SHORTCUTS, buildShortcutsSection());
        sectionPanels.put(Section.ABOUT, buildAboutSection());

        VBox optionsColumn = buildOptionsColumn();

        sectionContainer.setMinWidth(0);
        contentScroll = UiUtils.createVerticalScroll(sectionContainer, false);
        contentScroll.setMinWidth(0);
        HBox.setHgrow(contentScroll, Priority.ALWAYS);

        HBox masterDetail = new HBox(16, optionsColumn, contentScroll);
        masterDetail.getStyleClass().add("master-detail-pane");
        masterDetail.setMinHeight(0);
        setCenter(masterDetail);

        open();
    }

    /** Callback invoked when the "← Volver" button is clicked. */
    public void setOnBack(Runnable onBack) {
        this.onBack = onBack;
    }

    /** Callback invoked when the history sort order changes. */
    public void setOnHistoryOrderChanged(Runnable onHistoryOrderChanged) {
        this.onHistoryOrderChanged = onHistoryOrderChanged;
    }

    /** Callback invoked when the history grouping mode changes. */
    public void setOnHistoryGroupingChanged(Runnable onHistoryGroupingChanged) {
        this.onHistoryGroupingChanged = onHistoryGroupingChanged;
    }

    /** Callback invoked when the type tab display mode changes. */
    public void setOnTabDisplayModeChanged(Runnable onTabDisplayModeChanged) {
        this.onTabDisplayModeChanged = onTabDisplayModeChanged;
    }

    /** Callback invoked when any optional feature toggle changes. */
    public void setOnFeatureVisibilityChanged(Runnable onFeatureVisibilityChanged) {
        this.onFeatureVisibilityChanged = onFeatureVisibilityChanged;
    }

    /** Callback invoked after a backup archive has been restored successfully. */
    public void setOnDataRestored(Runnable onDataRestored) {
        this.onDataRestored = onDataRestored;
    }

    /** Opens settings on the default section and syncs controls with saved preferences. */
    public void open() {
        selectSection(Section.STARTUP_AND_LISTS);
        contentScroll.setVvalue(0);
        if (!backupInProgress) {
            UiUtils.hideError(locationStatusLabel);
            UiUtils.hideError(optimizeStatusLabel);
            UiUtils.hideError(backupStatusLabel);
            UiUtils.hideError(resetStatusLabel);
        }
        UiUtils.hideError(themeStatusLabel);
        syncWithPreferences();
        refreshStorageSummary();
    }

    private VBox buildOptionsColumn() {
        Label title = new Label("Ajustes");
        title.getStyleClass().add("modal-title");

        VBox optionsList = new VBox(8);
        for (Section section : Section.values()) {
            Button button = createSectionButton(section);
            sectionButtons.put(section, button);
            optionsList.getChildren().add(button);
        }

        ScrollPane optionsScroll = UiUtils.createVerticalScroll(optionsList, false);
        VBox.setVgrow(optionsScroll, Priority.ALWAYS);

        Button backButton = new Button("← Volver");
        backButton.setMaxWidth(Double.MAX_VALUE);
        backButton.setAccessibleText("Volver a la lista de obras");
        backButton.setOnAction(event -> {
            if (onBack != null) {
                onBack.run();
            }
        });

        VBox leftColumn = new VBox(10, title, backButton, optionsScroll);
        leftColumn.setMinWidth(OPTIONS_COLUMN_WIDTH);
        leftColumn.setPrefWidth(OPTIONS_COLUMN_WIDTH);
        leftColumn.setMaxWidth(OPTIONS_COLUMN_WIDTH);
        leftColumn.setMinHeight(0);
        return leftColumn;
    }

    private Button createSectionButton(Section section) {
        Label text = new Label(section.label);
        text.getStyleClass().add("settings-option-text");

        HBox content = new HBox(10, createSectionIcon(section.iconSvg), text);
        content.setAlignment(Pos.CENTER_LEFT);

        Button button = new Button();
        button.setGraphic(content);
        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        button.setMaxWidth(Double.MAX_VALUE);
        button.getStyleClass().add("side-list-item");
        button.setAccessibleText(section.label);
        button.setOnAction(event -> selectSection(section));
        return button;
    }

    private StackPane createSectionIcon(String svgContent) {
        SVGPath icon = new SVGPath();
        icon.setContent(svgContent);
        icon.getStyleClass().add("settings-icon");

        StackPane container = new StackPane(new Group(icon));
        container.setAlignment(Pos.CENTER);
        container.setMinSize(SECTION_ICON_SIZE, SECTION_ICON_SIZE);
        container.setPrefSize(SECTION_ICON_SIZE, SECTION_ICON_SIZE);
        container.setMaxSize(SECTION_ICON_SIZE, SECTION_ICON_SIZE);
        return container;
    }

    private void selectSection(Section section) {
        if (section == null || section == activeSection) {
            return;
        }
        activeSection = section;
        for (Map.Entry<Section, Button> entry : sectionButtons.entrySet()) {
            Button button = entry.getValue();
            if (entry.getKey() == section) {
                if (!button.getStyleClass().contains("side-list-item-selected")) {
                    button.getStyleClass().add("side-list-item-selected");
                }
            } else {
                button.getStyleClass().remove("side-list-item-selected");
            }
        }
        sectionContainer.getChildren().setAll(sectionPanels.get(section));
        contentScroll.setVvalue(0);
        if (section == Section.DATA_AND_BACKUPS || section == Section.ABOUT) {
            refreshStorageSummary();
        }
    }

    private VBox buildStartupAndListsSection() {
        Label sectionTitle = new Label("Inicio y listas");
        sectionTitle.getStyleClass().add("section-subtitle");

        defaultTabCombo.getItems().addAll(
                null,
                ArtworkType.FILM,
                ArtworkType.SERIE,
                ArtworkType.VIDEOGAME,
                ArtworkType.BOOK);
        defaultTabCombo.setMaxWidth(Double.MAX_VALUE);
        UiUtils.configureComboBox(defaultTabCombo, this::formatTab);
        defaultTabCombo.valueProperty().addListener((obs, previous, next) -> {
            if (!syncing) {
                AppPreferences.setDefaultTab(next);
            }
        });

        defaultViewSelector.setFullWidth(true);
        defaultViewSelector.setOnChange(pending -> {
            if (!syncing) {
                AppPreferences.setDefaultPending(pending);
            }
        });

        historyOrderSelector.setFullWidth(true);
        historyOrderSelector.setOnChange(newest -> {
            if (!syncing) {
                AppPreferences.setHistoryNewestFirst(newest);
                if (onHistoryOrderChanged != null) {
                    onHistoryOrderChanged.run();
                }
            }
        });

        historyGroupingSelector.setFullWidth(true);
        historyGroupingSelector.setOnChange(grouping -> {
            if (!syncing) {
                AppPreferences.setHistoryGrouping(grouping);
                if (onHistoryGroupingChanged != null) {
                    onHistoryGroupingChanged.run();
                }
            }
        });

        tabDisplayModeSelector.setFullWidth(true);
        tabDisplayModeSelector.setOnChange(mode -> {
            if (!syncing) {
                AppPreferences.setTypeTabDisplayMode(mode);
                if (onTabDisplayModeChanged != null) {
                    onTabDisplayModeChanged.run();
                }
            }
        });

        collapsePendingToggle.selectedProperty().addListener((obs, previous, checked) -> {
            if (!syncing) {
                AppPreferences.setCollapsePendingDefault(Boolean.TRUE.equals(checked));
            }
        });

        collapsePastHistoryToggle.selectedProperty().addListener((obs, previous, checked) -> {
            if (!syncing) {
                AppPreferences.setCollapsePastHistoryDefault(Boolean.TRUE.equals(checked));
            }
        });

        VBox collapseOptions = new VBox(8,
                ToggleSwitch.createSettingRow(
                        "Plegar «Pendientes» al iniciar",
                        "Mantiene visible la sección «En curso».",
                        collapsePendingToggle),
                ToggleSwitch.createSettingRow(
                        "Plegar periodos anteriores en Historial",
                        "Deja abierto solo el mes o año actual según la agrupación.",
                        collapsePastHistoryToggle));

        VBox card = new VBox(14,
                sectionTitle,
                UiUtils.createFieldGroup("Pestaña inicial", defaultTabCombo),
                UiUtils.createFieldGroup("Modo de pestañas de tipo",
                        tabDisplayModeSelector, tabDisplayModeSelector.getFocusControl()),
                UiUtils.createFieldGroup("Vista inicial", defaultViewSelector, defaultViewSelector.getFocusControl()),
                UiUtils.createFieldGroup("Orden del historial por fecha de completado",
                        historyOrderSelector, historyOrderSelector.getFocusControl()),
                UiUtils.createFieldGroup("Separadores del historial",
                        historyGroupingSelector, historyGroupingSelector.getFocusControl()),
                UiUtils.createFieldGroup("Secciones al iniciar", collapseOptions));
        card.getStyleClass().add("form-panel");
        return card;
    }

    private VBox buildFeaturesSection() {
        Label intro = new Label(
                "Activa o desactiva apartados opcionales de la interfaz. "
                        + "Desactivar una función solo la oculta y nunca borra datos guardados.");
        intro.getStyleClass().add("muted-text");
        intro.setWrapText(true);

        VBox artworkRows = new VBox(8);
        VBox reviewRows = new VBox(8);
        for (Feature feature : Feature.values()) {
            ToggleSwitch toggle = new ToggleSwitch();
            toggle.selectedProperty().addListener((obs, previous, selected) -> {
                if (!syncing) {
                    AppPreferences.setFeatureEnabled(feature, Boolean.TRUE.equals(selected));
                    enableAllFeaturesButton.setDisable(AppPreferences.getFeatureVisibility().isAllEnabled());
                    if (onFeatureVisibilityChanged != null) {
                        onFeatureVisibilityChanged.run();
                    }
                }
            });
            featureToggles.put(feature, toggle);
            HBox row = ToggleSwitch.createSettingRow(feature.label(), feature.description(), toggle);
            if (feature.isArtworkFeature()) {
                artworkRows.getChildren().add(row);
            } else {
                reviewRows.getChildren().add(row);
            }
        }

        Label artworkTitle = new Label("Obras");
        artworkTitle.getStyleClass().add("section-subtitle");
        VBox artworkCard = new VBox(10, artworkTitle, artworkRows);
        artworkCard.getStyleClass().add("form-panel");

        Label reviewTitle = new Label("Registros");
        reviewTitle.getStyleClass().add("section-subtitle");
        VBox reviewCard = new VBox(10, reviewTitle, reviewRows);
        reviewCard.getStyleClass().add("form-panel");

        enableAllFeaturesButton.setAccessibleText("Activar todas las funciones opcionales");
        enableAllFeaturesButton.setOnAction(event -> {
            AppPreferences.resetFeatureVisibility();
            syncWithPreferences();
            if (onFeatureVisibilityChanged != null) {
                onFeatureVisibilityChanged.run();
            }
        });
        HBox actionsRow = new HBox(enableAllFeaturesButton);
        actionsRow.setAlignment(Pos.CENTER_RIGHT);

        return new VBox(14, intro, artworkCard, reviewCard, actionsRow);
    }

    private VBox buildAppearanceSection() {
        Label sectionTitle = new Label("Apariencia");
        sectionTitle.getStyleClass().add("section-subtitle");

        themeSelector.setFullWidth(true);
        themeSelector.setOnChange(mode -> {
            if (!syncing) {
                ThemeManager.setMode(mode);
            }
        });

        FlowPane presetsRow = new FlowPane(8, 8);
        for (ColorPreset preset : ColorPreset.values()) {
            presetsRow.getChildren().add(createPresetButton(preset));
        }
        presetsRow.getChildren().add(createCustomPresetButton());

        GridPane colorGrid = new GridPane();
        colorGrid.setHgap(24);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        c1.setHgrow(Priority.ALWAYS);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        c2.setHgrow(Priority.ALWAYS);
        colorGrid.getColumnConstraints().addAll(c1, c2);
        colorGrid.add(createColorColumn("Modo claro", "claro", true,
                lightAccentPicker, lightBgPicker, lightSurfacePicker, lightStarsPicker, lightPartTagPicker), 0, 0);
        colorGrid.add(createColorColumn("Modo oscuro", "oscuro", false,
                darkAccentPicker, darkBgPicker, darkSurfacePicker, darkStarsPicker, darkPartTagPicker), 1, 0);

        Button saveCustomThemeButton = new Button("Guardar en «Mi tema»");
        saveCustomThemeButton.getStyleClass().add("primary-button");
        saveCustomThemeButton.setAccessibleText("Guardar la configuración de colores actual en Mi tema");
        saveCustomThemeButton.setOnAction(event -> {
            ThemeManager.saveCurrentAsCustomPreset();
            updateCustomPresetButton();
            showStatusLabel(themeStatusLabel, "Configuración guardada en «Mi tema».", BackupStatus.SUCCESS);
        });

        Button resetButton = new Button("Restablecer colores");
        resetButton.getStyleClass().add("danger-solid-button");
        resetButton.setAccessibleText("Restablecer colores por defecto");
        resetButton.setOnAction(event -> {
            ThemeManager.resetColors();
            UiUtils.hideError(themeStatusLabel);
            syncWithPreferences();
        });
        HBox actionsRow = new HBox(10, saveCustomThemeButton, resetButton);
        actionsRow.setAlignment(Pos.CENTER_RIGHT);

        themeStatusLabel.setWrapText(true);
        UiUtils.hideError(themeStatusLabel);

        VBox card = new VBox(14,
                sectionTitle,
                UiUtils.createFieldGroup("Tema", themeSelector, themeSelector.getFocusControl()),
                UiUtils.createFieldGroup("Paletas rápidas", presetsRow),
                UiUtils.createFieldGroup("Colores personalizados", colorGrid),
                actionsRow,
                themeStatusLabel);
        card.getStyleClass().add("form-panel");
        return card;
    }

    private VBox createColorColumn(
            String title,
            String modeSuffix,
            boolean isLight,
            ColorPicker accent,
            ColorPicker background,
            ColorPicker surface,
            ColorPicker stars,
            ColorPicker partTag) {
        Label header = new Label(title);
        header.getStyleClass().add("subgroup-title");
        return new VBox(8,
                header,
                createColorRow("Color primario", accent, "Color primario en modo " + modeSuffix, isLight),
                createColorRow("Color secundario", surface, "Color secundario (paneles y tarjetas) en modo " + modeSuffix, isLight),
                createColorRow("Fondo", background, "Color de fondo en modo " + modeSuffix, isLight),
                createColorRow("Estrellas", stars, "Color de estrellas en modo " + modeSuffix, isLight),
                createColorRow("Temporadas / DLC", partTag, "Color de etiquetas de temporadas y DLCs en modo " + modeSuffix, isLight));
    }

    private Button createPresetButton(ColorPreset preset) {
        Circle swatch = new Circle(6, ThemeManager.parseColor(preset.getDark().accent(), Color.GOLD));
        swatch.getStyleClass().add("palette-swatch");

        Button button = new Button(preset.getLabel(), swatch);
        button.setGraphicTextGap(8);
        button.setAccessibleText("Aplicar paleta " + preset.getLabel());
        button.setOnAction(event -> {
            ThemeManager.applyPreset(preset);
            UiUtils.hideError(themeStatusLabel);
            syncWithPreferences();
        });
        return button;
    }

    private Button createCustomPresetButton() {
        customPresetSwatch = new Circle(6);
        customPresetSwatch.getStyleClass().add("palette-swatch");

        customPresetButton = new Button("", customPresetSwatch);
        customPresetButton.setGraphicTextGap(8);
        customPresetButton.setAccessibleText("Aplicar tema personalizado guardado");
        customPresetButton.setOnAction(event -> {
            if (ThemeManager.applyCustomPreset()) {
                UiUtils.hideError(themeStatusLabel);
                syncWithPreferences();
            }
        });
        updateCustomPresetButton();
        return customPresetButton;
    }

    private void updateCustomPresetButton() {
        if (customPresetButton == null || customPresetSwatch == null) {
            return;
        }
        PaletteColors customDark = ThemeManager.getCustomDarkColors();
        if (customDark != null) {
            customPresetButton.setText("Mi tema");
            customPresetButton.setDisable(false);
            customPresetSwatch.setFill(ThemeManager.parseColor(customDark.accent(), Color.GOLD));
        } else {
            customPresetButton.setText("Mi tema (vacío)");
            customPresetButton.setDisable(true);
            customPresetSwatch.setFill(Color.TRANSPARENT);
        }
    }

    private HBox createColorRow(String text, ColorPicker picker, String accessibleText, boolean isLight) {
        Label label = new Label(text);
        label.getStyleClass().add("muted-text");
        label.setLabelFor(picker);
        label.setMinWidth(118);

        picker.setAccessibleText(accessibleText);
        picker.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(picker, Priority.ALWAYS);
        picker.setOnAction(event -> {
            if (!syncing) {
                saveColorsFromPickers(isLight);
            }
        });

        HBox row = new HBox(10, label, picker);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void saveColorsFromPickers(boolean isLight) {
        if (isLight) {
            ThemeManager.setLightColors(new PaletteColors(
                    ThemeManager.toHex(lightAccentPicker.getValue()),
                    ThemeManager.toHex(lightBgPicker.getValue()),
                    ThemeManager.toHex(lightSurfacePicker.getValue()),
                    ThemeManager.toHex(lightStarsPicker.getValue()),
                    ThemeManager.toHex(lightPartTagPicker.getValue())));
        } else {
            ThemeManager.setDarkColors(new PaletteColors(
                    ThemeManager.toHex(darkAccentPicker.getValue()),
                    ThemeManager.toHex(darkBgPicker.getValue()),
                    ThemeManager.toHex(darkSurfacePicker.getValue()),
                    ThemeManager.toHex(darkStarsPicker.getValue()),
                    ThemeManager.toHex(darkPartTagPicker.getValue())));
        }
    }

    private VBox buildDataAndBackupsSection() {
        Label locationTitle = new Label("Ubicación de la base de datos");
        locationTitle.getStyleClass().add("section-subtitle");

        dataDirField.setEditable(false);
        dataDirField.setAccessibleText("Ruta de datos locales de LocalCheckflist");

        Label locationDescription = new Label(
                "Carpeta donde se guardan la base de datos SQLite (checkflist.db) "
                        + "y las portadas e iconos locales (covers/).");
        locationDescription.getStyleClass().add("muted-text");
        locationDescription.setWrapText(true);

        changeDataDirButton.setOnAction(event -> handleChooseDataDirectory());
        defaultDataDirButton.setOnAction(event ->
                promptAndChangeDataDirectory(backupService.getDefaultDataDirectory()));

        HBox locationActions = new HBox(10, changeDataDirButton, defaultDataDirButton);
        locationActions.setAlignment(Pos.CENTER_LEFT);

        locationStatusLabel.setWrapText(true);
        UiUtils.hideError(locationStatusLabel);

        VBox locationCard = new VBox(14,
                locationTitle,
                UiUtils.createFieldGroup("Carpeta activa", dataDirField),
                locationDescription,
                locationActions,
                locationStatusLabel);
        locationCard.getStyleClass().add("form-panel");

        Label sectionTitle = new Label("Copias de seguridad");
        sectionTitle.getStyleClass().add("section-subtitle");

        Label description = new Label(
                "Exporta una copia en formato .zip con la base de datos SQLite y las portadas e iconos locales, "
                        + "o restaura una copia anterior.");
        description.getStyleClass().add("muted-text");
        description.setWrapText(true);

        exportBackupButton.getStyleClass().add("primary-button");
        exportBackupButton.setOnAction(event -> handleExportBackup());

        restoreBackupButton.getStyleClass().add("danger-button");
        restoreBackupButton.setOnAction(event -> handleRestoreBackup());

        HBox backupActions = new HBox(10, exportBackupButton, restoreBackupButton);
        backupActions.setAlignment(Pos.CENTER_LEFT);

        backupStatusLabel.setWrapText(true);
        UiUtils.hideError(backupStatusLabel);

        VBox backupCard = new VBox(14,
                sectionTitle,
                description,
                backupActions,
                backupStatusLabel);
        backupCard.getStyleClass().add("form-panel");

        Label imagesTitle = new Label("Imágenes guardadas");
        imagesTitle.getStyleClass().add("section-subtitle");

        coversStorageLabel.getStyleClass().add("muted-text");
        coversStorageLabel.setWrapText(true);

        Label optimizeDescription = new Label(
                "Redimensiona y recomprime las portadas (máx. 900 px JPEG) e iconos (máx. 256 px, "
                        + "conservando PNG solo si tienen transparencia real). "
                        + "Si cambia la extensión de un archivo, la referencia en SQLite se actualiza antes de borrar el antiguo.");
        optimizeDescription.getStyleClass().add("muted-text");
        optimizeDescription.setWrapText(true);

        optimizeImagesButton.setOnAction(event -> handleOptimizeImages());
        cleanMaintenanceButton.setOnAction(event -> handleCleanMaintenance());
        HBox imageActions = new HBox(10, optimizeImagesButton, cleanMaintenanceButton);
        imageActions.setAlignment(Pos.CENTER_LEFT);
        optimizeStatusLabel.setWrapText(true);
        UiUtils.hideError(optimizeStatusLabel);

        VBox imagesCard = new VBox(12,
                imagesTitle,
                coversStorageLabel,
                optimizeDescription,
                imageActions,
                optimizeStatusLabel);
        imagesCard.getStyleClass().add("form-panel");

        Label resetTitle = new Label("Restablecer base de datos");
        resetTitle.getStyleClass().add("section-subtitle");

        Label resetDescription = new Label(
                "Elimina permanentemente todas las obras, registros, categorías, franquicias, "
                        + "plataformas y portadas locales para empezar desde cero.");
        resetDescription.getStyleClass().add("muted-text");
        resetDescription.setWrapText(true);

        resetDatabaseButton.getStyleClass().add("danger-solid-button");
        resetDatabaseButton.setOnAction(event -> handleResetDatabase());

        resetStatusLabel.setWrapText(true);
        UiUtils.hideError(resetStatusLabel);

        VBox resetCard = new VBox(14,
                resetTitle,
                resetDescription,
                resetDatabaseButton,
                resetStatusLabel);
        resetCard.getStyleClass().add("form-panel");

        updateDataDirControls();
        return new VBox(14, locationCard, backupCard, imagesCard, resetCard);
    }

    private void handleOptimizeImages() {
        setBackupBusy(true, optimizeStatusLabel, "Optimizando imágenes guardadas…");
        Task<ImageOptimizationSummary> task = new Task<>() {
            @Override
            protected ImageOptimizationSummary call() throws Exception {
                return backupService.optimizeStoredImages();
            }
        };
        task.setOnSucceeded(event -> {
            ImageOptimizationSummary summary = task.getValue();
            UiUtils.clearImageCache();
            setBackupBusy(false, null, null);
            refreshStorageSummary();
            String message;
            if (summary.totalScanned() == 0) {
                message = "No hay imágenes guardadas en covers/.";
            } else if (summary.optimizedCount() == 0) {
                message = "Se revisaron " + summary.totalScanned()
                        + " imágenes; todas estaban ya optimizadas.";
            } else {
                message = "Optimizadas " + summary.optimizedCount() + " de "
                        + summary.totalScanned() + " imágenes (ahorro: "
                        + Formats.formatByteSize(summary.bytesSaved()) + ").";
            }
            showStatusLabel(optimizeStatusLabel, message, BackupStatus.SUCCESS);
            if (summary.optimizedCount() > 0 && onDataRestored != null) {
                onDataRestored.run();
            }
        });
        task.setOnFailed(event -> {
            setBackupBusy(false, null, null);
            String message = "No se pudieron optimizar las imágenes guardadas.";
            showStatusLabel(optimizeStatusLabel, message, BackupStatus.ERROR);
            ConfirmDialog.showError(getOwnerWindow(), "Error al optimizar imágenes", message);
        });
        UiUtils.runDaemonTask(task, "image-batch-optimize");
    }

    private void handleCleanMaintenance() {
        setBackupBusy(true, optimizeStatusLabel, "Limpiando imágenes huérfanas y compactando la base de datos…");
        Task<MaintenanceSummary> task = new Task<>() {
            @Override
            protected MaintenanceSummary call() throws Exception {
                return backupService.cleanOrphanedImagesAndCompact();
            }
        };
        task.setOnSucceeded(event -> {
            MaintenanceSummary summary = task.getValue();
            UiUtils.clearImageCache();
            setBackupBusy(false, null, null);
            refreshStorageSummary();
            String message;
            if (summary.orphanFilesDeleted() == 0 && summary.databaseBytesSaved() == 0) {
                message = "No se encontraron imágenes huérfanas; base de datos compactada.";
            } else {
                String filesWord = summary.orphanFilesDeleted() == 1 ? " huérfana" : " huérfanas";
                message = "Eliminadas " + summary.orphanFilesDeleted() + filesWord
                        + " (" + Formats.formatByteSize(summary.orphanBytesFreed())
                        + ") y compactada la BD (ahorro: "
                        + Formats.formatByteSize(summary.databaseBytesSaved()) + ").";
            }
            showStatusLabel(optimizeStatusLabel, message, BackupStatus.SUCCESS);
        });
        task.setOnFailed(event -> {
            setBackupBusy(false, null, null);
            String message = "No se pudo completar el mantenimiento de almacenamiento.";
            showStatusLabel(optimizeStatusLabel, message, BackupStatus.ERROR);
            ConfirmDialog.showError(getOwnerWindow(), "Error de mantenimiento", message);
        });
        UiUtils.runDaemonTask(task, "storage-maintenance");
    }

    private void refreshStorageSummary() {
        Path activeDir = backupService.getDataDirectory().toAbsolutePath().normalize();
        aboutDataDirLabel.setText(activeDir.toString());
        Task<StorageSummary> task = new Task<>() {
            @Override
            protected StorageSummary call() throws Exception {
                return backupService.getStorageSummary();
            }
        };
        task.setOnSucceeded(event -> {
            StorageSummary summary = task.getValue();
            String filesWord = summary.coversFileCount() == 1 ? " archivo" : " archivos";
            String coversText = summary.coversFileCount() + filesWord
                    + " · " + Formats.formatByteSize(summary.coversBytes());
            coversStorageLabel.setText("Uso actual de covers/: " + coversText);
            aboutDbSizeLabel.setText(Formats.formatByteSize(summary.databaseBytes()));
            aboutCoversSizeLabel.setText(coversText);
            aboutTotalSizeLabel.setText(Formats.formatByteSize(summary.totalBytes()));
        });
        task.setOnFailed(event -> {
            coversStorageLabel.setText("No se pudo calcular el uso de covers/.");
            aboutDbSizeLabel.setText("—");
            aboutCoversSizeLabel.setText("—");
            aboutTotalSizeLabel.setText("—");
        });
        UiUtils.runDaemonTask(task, "storage-summary");
    }

    private void handleChooseDataDirectory() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Seleccionar carpeta para la base de datos");
        Path currentDir = backupService.getDataDirectory();
        if (Files.isDirectory(currentDir)) {
            chooser.setInitialDirectory(currentDir.toFile());
        }
        File selected = chooser.showDialog(getOwnerWindow());
        if (selected == null) {
            return;
        }
        promptAndChangeDataDirectory(selected.toPath());
    }

    private void promptAndChangeDataDirectory(Path targetDirectory) {
        if (targetDirectory == null) {
            return;
        }
        Path currentDir = backupService.getDataDirectory().toAbsolutePath().normalize();
        Path normalizedTarget = targetDirectory.toAbsolutePath().normalize();
        if (normalizedTarget.equals(currentDir)) {
            showStatusLabel(locationStatusLabel,
                    "La carpeta seleccionada ya es la ubicación actual.", BackupStatus.INFO);
            return;
        }
        if (normalizedTarget.startsWith(currentDir) || currentDir.startsWith(normalizedTarget)) {
            String message = "La nueva carpeta no puede estar dentro de la carpeta actual ni contenerla.";
            showStatusLabel(locationStatusLabel, message, BackupStatus.ERROR);
            ConfirmDialog.showError(getOwnerWindow(), "Carpeta no válida", message);
            return;
        }

        MigrationChoice choice = showMigrationDialog(
                normalizedTarget, backupService.hasDatabaseAt(normalizedTarget));
        if (choice == MigrationChoice.CANCEL) {
            return;
        }

        boolean migrate = choice == MigrationChoice.MIGRATE_AND_DELETE
                || choice == MigrationChoice.MIGRATE_AND_KEEP;
        boolean deleteOld = choice == MigrationChoice.MIGRATE_AND_DELETE;

        setBackupBusy(true, locationStatusLabel,
                migrate ? "Migrando datos a la nueva carpeta…" : "Cambiando ubicación de datos…");
        Task<DataDirectoryChangeResult> task = new Task<>() {
            @Override
            protected DataDirectoryChangeResult call() throws Exception {
                return backupService.changeDataDirectory(normalizedTarget, migrate, deleteOld);
            }
        };
        task.setOnSucceeded(event -> {
            DataDirectoryChangeResult result = task.getValue();
            boolean isDefault = result.newDirectory().equals(backupService.getDefaultDataDirectory());
            AppPreferences.setCustomDataDir(isDefault ? null : result.newDirectory());
            setBackupBusy(false, null, null);
            updateDataDirControls();

            String message;
            if (result.migrated() && result.oldDataDeleted()) {
                if (result.oldDirectoryRemoved()) {
                    message = "Datos migrados a «" + result.newDirectory()
                            + "» y carpeta anterior eliminada.";
                } else {
                    message = "Datos migrados a «" + result.newDirectory()
                            + "». Se eliminaron los datos de LocalCheckflist en la carpeta anterior, "
                            + "pero la carpeta se conservó porque contiene otros archivos.";
                }
            } else if (result.migrated()) {
                message = "Datos migrados a «" + result.newDirectory()
                        + "». Se ha conservado la carpeta anterior.";
            } else {
                message = "Ubicación cambiada a «" + result.newDirectory() + "» sin migrar datos.";
            }
            showStatusLabel(locationStatusLabel, message, BackupStatus.SUCCESS);
            refreshStorageSummary();
            if (onDataRestored != null) {
                onDataRestored.run();
            }
        });
        task.setOnFailed(event -> {
            setBackupBusy(false, null, null);
            updateDataDirControls();
            Throwable cause = task.getException();
            String message = cause instanceof IllegalArgumentException && cause.getMessage() != null
                    ? cause.getMessage()
                    : "No se pudo cambiar la ubicación de la base de datos.";
            showStatusLabel(locationStatusLabel, message, BackupStatus.ERROR);
            ConfirmDialog.showError(getOwnerWindow(), "Error al cambiar ubicación", message);
        });
        UiUtils.runDaemonTask(task, "data-dir-change");
    }

    private MigrationChoice showMigrationDialog(Path targetDir, boolean targetHasDatabase) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        Window owner = getOwnerWindow();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setResizable(false);
        dialog.setTitle("Cambiar ubicación de datos");

        MigrationChoice[] result = {MigrationChoice.CANCEL};

        Label header = new Label("Cambiar ubicación de datos");
        header.getStyleClass().add("modal-title");
        header.setWrapText(true);

        String message = "Nueva carpeta seleccionada:\n" + targetDir + "\n\n"
                + "¿Quieres migrar la base de datos y las portadas actuales a la nueva ubicación?";
        if (targetHasDatabase) {
            message += "\n\nAviso: la carpeta de destino ya contiene un archivo checkflist.db. "
                    + "Si migras tus datos actuales, se sobrescribirá; si cambias sin migrar, "
                    + "se abrirá esa base de datos existente.";
        }
        Label body = new Label(message);
        body.getStyleClass().add("confirm-text");
        body.setWrapText(true);

        Button migrateAndDeleteButton = new Button("Migrar y borrar la carpeta anterior");
        migrateAndDeleteButton.getStyleClass().add("primary-button");
        migrateAndDeleteButton.setMaxWidth(Double.MAX_VALUE);
        migrateAndDeleteButton.setDefaultButton(true);
        migrateAndDeleteButton.setOnAction(event -> {
            result[0] = MigrationChoice.MIGRATE_AND_DELETE;
            dialog.close();
        });

        Button migrateAndKeepButton = new Button("Migrar y conservar la carpeta anterior");
        migrateAndKeepButton.setMaxWidth(Double.MAX_VALUE);
        migrateAndKeepButton.setOnAction(event -> {
            result[0] = MigrationChoice.MIGRATE_AND_KEEP;
            dialog.close();
        });

        Button switchOnlyButton = new Button("Cambiar sin migrar");
        switchOnlyButton.setMaxWidth(Double.MAX_VALUE);
        switchOnlyButton.setOnAction(event -> {
            result[0] = MigrationChoice.SWITCH_ONLY;
            dialog.close();
        });

        VBox choicesBox = new VBox(8, migrateAndDeleteButton, migrateAndKeepButton, switchOnlyButton);

        Button cancelButton = new Button("Cancelar");
        cancelButton.setCancelButton(true);
        cancelButton.setOnAction(event -> {
            result[0] = MigrationChoice.CANCEL;
            dialog.close();
        });

        HBox actions = new HBox(10, cancelButton);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getStyleClass().add("modal-actions");

        VBox root = new VBox(14, header, body, choicesBox, actions);
        root.getStyleClass().add("modal-container");
        root.setPrefWidth(460);
        root.setMinWidth(400);

        Scene scene = new Scene(root);
        ThemeManager.apply(scene, dialog);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                event.consume();
                result[0] = MigrationChoice.CANCEL;
                dialog.close();
            }
        });

        dialog.setScene(scene);
        dialog.showAndWait();
        return result[0];
    }

    private void updateDataDirControls() {
        Path activeDir = backupService.getDataDirectory().toAbsolutePath().normalize();
        Path defaultDir = backupService.getDefaultDataDirectory().toAbsolutePath().normalize();
        dataDirField.setText(activeDir.toString());
        if (!backupInProgress) {
            defaultDataDirButton.setDisable(activeDir.equals(defaultDir));
        }
    }

    private void handleExportBackup() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exportar copia de seguridad");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Copia de seguridad (*.zip)", "*.zip"));
        chooser.setInitialFileName("localcheckflist-backup-" + LocalDate.now() + ".zip");
        File file = chooser.showSaveDialog(getOwnerWindow());
        if (file == null) {
            return;
        }

        setBackupBusy(true, backupStatusLabel, "Exportando copia de seguridad…");
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                backupService.exportBackup(file.toPath());
                return null;
            }
        };
        task.setOnSucceeded(event -> {
            setBackupBusy(false, null, null);
            showStatusLabel(backupStatusLabel,
                    "Copia de seguridad guardada en: " + file.getAbsolutePath(), BackupStatus.SUCCESS);
        });
        task.setOnFailed(event -> {
            setBackupBusy(false, null, null);
            String message = "No se pudo exportar la copia de seguridad.";
            showStatusLabel(backupStatusLabel, message, BackupStatus.ERROR);
            ConfirmDialog.showError(getOwnerWindow(), "Error al exportar", message);
        });
        UiUtils.runDaemonTask(task, "backup-export");
    }

    private void handleRestoreBackup() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Seleccionar copia de seguridad");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Copia de seguridad (*.zip)", "*.zip"));
        File file = chooser.showOpenDialog(getOwnerWindow());
        if (file == null) {
            return;
        }

        boolean confirmed = ConfirmDialog.show(
                getOwnerWindow(),
                "¿Restaurar copia de seguridad?",
                "Se sustituirán todos los datos actuales (obras, registros, plataformas y portadas locales) "
                        + "por el contenido de «" + file.getName() + "».\n\nEsta acción no se puede deshacer.",
                "Cancelar",
                "Restaurar copia",
                true);
        if (!confirmed) {
            return;
        }

        setBackupBusy(true, backupStatusLabel, "Restaurando copia de seguridad…");
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                backupService.restoreBackup(file.toPath());
                return null;
            }
        };
        task.setOnSucceeded(event -> {
            setBackupBusy(false, null, null);
            showStatusLabel(backupStatusLabel, "Copia de seguridad restaurada correctamente.", BackupStatus.SUCCESS);
            refreshStorageSummary();
            if (onDataRestored != null) {
                onDataRestored.run();
            }
        });
        task.setOnFailed(event -> {
            setBackupBusy(false, null, null);
            Throwable cause = task.getException();
            String message;
            if (cause instanceof IllegalArgumentException
                    && cause.getMessage() != null
                    && cause.getMessage().contains("512 MB")) {
                message = "La copia supera el límite máximo permitido de extracción (512 MB).";
            } else if (cause instanceof IllegalArgumentException) {
                message = "El archivo seleccionado no es una copia de seguridad válida de LocalCheckflist.";
            } else {
                message = "No se pudo restaurar la copia de seguridad.";
            }
            showStatusLabel(backupStatusLabel, message, BackupStatus.ERROR);
            ConfirmDialog.showError(getOwnerWindow(), "Error al restaurar", message);
        });
        UiUtils.runDaemonTask(task, "backup-restore");
    }

    private void handleResetDatabase() {
        boolean confirmed = ConfirmDialog.show(
                getOwnerWindow(),
                "¿Restablecer la base de datos?",
                "Se eliminarán permanentemente todas las obras, registros, categorías, franquicias, "
                        + "plataformas y portadas locales.\n\nEsta acción no se puede deshacer.",
                "Cancelar",
                "Restablecer",
                true);
        if (!confirmed) {
            return;
        }

        setBackupBusy(true, resetStatusLabel, "Restableciendo base de datos…");
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                backupService.resetDatabase();
                return null;
            }
        };
        task.setOnSucceeded(event -> {
            setBackupBusy(false, null, null);
            showStatusLabel(resetStatusLabel, "Base de datos restablecida correctamente.", BackupStatus.SUCCESS);
            refreshStorageSummary();
            if (onDataRestored != null) {
                onDataRestored.run();
            }
        });
        task.setOnFailed(event -> {
            setBackupBusy(false, null, null);
            String message = "No se pudo restablecer la base de datos.";
            showStatusLabel(resetStatusLabel, message, BackupStatus.ERROR);
            ConfirmDialog.showError(getOwnerWindow(), "Error al restablecer", message);
        });
        UiUtils.runDaemonTask(task, "database-reset");
    }

    private void setBackupBusy(boolean busy, Label targetLabel, String statusMessage) {
        backupInProgress = busy;
        changeDataDirButton.setDisable(busy);
        defaultDataDirButton.setDisable(busy
                || backupService.getDataDirectory().toAbsolutePath().normalize()
                        .equals(backupService.getDefaultDataDirectory().toAbsolutePath().normalize()));
        exportBackupButton.setDisable(busy);
        restoreBackupButton.setDisable(busy);
        optimizeImagesButton.setDisable(busy);
        cleanMaintenanceButton.setDisable(busy);
        resetDatabaseButton.setDisable(busy);
        if (targetLabel != null && statusMessage != null) {
            showStatusLabel(targetLabel, statusMessage, BackupStatus.INFO);
        }
    }

    private void showStatusLabel(Label target, String message, BackupStatus status) {
        target.getStyleClass().removeAll("secondary-text", "image-status-ok", "error-message");
        switch (status) {
            case SUCCESS -> {
                target.setText("✓ " + message);
                target.getStyleClass().add("image-status-ok");
            }
            case ERROR -> {
                target.setText("✕ " + message);
                target.getStyleClass().add("error-message");
            }
            case INFO -> {
                target.setText(message);
                target.getStyleClass().add("secondary-text");
            }
        }
        target.setVisible(true);
        target.setManaged(true);
    }

    private Window getOwnerWindow() {
        return getScene() != null ? getScene().getWindow() : null;
    }

    private VBox buildShortcutsSection() {
        Label sectionTitle = new Label("Atajos de teclado");
        sectionTitle.getStyleClass().add("section-subtitle");

        VBox list = new VBox(8,
                createShortcutRow("Ctrl+N", "Crear un nuevo registro"),
                createShortcutRow("Ctrl+F", "Enfocar el campo de búsqueda"),
                createShortcutRow("Esc", "Cerrar el panel de filtros, ficha, ajustes o diálogo activo"),
                createShortcutRow("Intro", "Confirmar la acción principal del diálogo"));

        VBox card = new VBox(12, sectionTitle, list);
        card.getStyleClass().add("form-panel");
        return card;
    }

    private VBox buildAboutSection() {
        Label appTitle = new Label("LocalCheckflist " + APP_VERSION);
        appTitle.getStyleClass().add("section-subtitle");

        Label appDescription = new Label(
                "Seguimiento personal local de películas, series, videojuegos y libros con base de datos SQLite.");
        appDescription.getStyleClass().add("muted-text");
        appDescription.setWrapText(true);

        aboutDataDirLabel.getStyleClass().add("secondary-text");
        aboutDataDirLabel.setWrapText(true);

        VBox infoCard = new VBox(10,
                appTitle,
                appDescription,
                UiUtils.createFieldGroup("Ubicación activa de datos", aboutDataDirLabel));
        infoCard.getStyleClass().add("form-panel");

        Label storageTitle = new Label("Desglose de almacenamiento");
        storageTitle.getStyleClass().add("section-subtitle");

        VBox storageRows = new VBox(8,
                createStorageRow("Base de datos (checkflist.db + sidecars)", aboutDbSizeLabel),
                createStorageRow("Portadas e iconos (covers/)", aboutCoversSizeLabel),
                createStorageRow("Espacio total", aboutTotalSizeLabel));

        VBox storageCard = new VBox(12, storageTitle, storageRows);
        storageCard.getStyleClass().add("form-panel");

        return new VBox(14, infoCard, storageCard);
    }

    private HBox createStorageRow(String title, Label valueLabel) {
        Label label = new Label(title);
        label.getStyleClass().add("muted-text");
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);

        valueLabel.getStyleClass().add("record-status");

        HBox row = new HBox(12, label, valueLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private String formatTab(ArtworkType type) {
        if (type == null) {
            return "Todo";
        }
        return switch (type) {
            case FILM -> "Películas";
            case SERIE -> "Series";
            case VIDEOGAME -> "Videojuegos";
            case BOOK -> "Libros";
        };
    }

    private HBox createShortcutRow(String shortcut, String description) {
        Label keyLabel = new Label(shortcut);
        keyLabel.getStyleClass().add("shortcut-key");
        keyLabel.setMinWidth(74);
        keyLabel.setAlignment(Pos.CENTER);

        Label descLabel = new Label(description);
        descLabel.getStyleClass().add("muted-text");
        descLabel.setWrapText(true);

        HBox row = new HBox(12, keyLabel, descLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    /** Synchronizes all settings controls with saved preferences without switching sections. */
    private void syncWithPreferences() {
        syncing = true;
        try {
            themeSelector.setValue(ThemeManager.getMode());
            loadPaletteIntoPickers(ThemeManager.getLightColors(),
                    lightAccentPicker, lightBgPicker, lightSurfacePicker, lightStarsPicker, lightPartTagPicker,
                    "#e0a800", "#f4f5f7", "#ffffff", "#c98a00", "#7c3aed");
            loadPaletteIntoPickers(ThemeManager.getDarkColors(),
                    darkAccentPicker, darkBgPicker, darkSurfacePicker, darkStarsPicker, darkPartTagPicker,
                    "#eab308", "#111317", "#191d24", "#facc15", "#a78bfa");
            defaultTabCombo.setValue(AppPreferences.getDefaultTab());
            tabDisplayModeSelector.setValue(AppPreferences.getTypeTabDisplayMode());
            defaultViewSelector.setValue(AppPreferences.isDefaultPending());
            historyOrderSelector.setValue(AppPreferences.isHistoryNewestFirst());
            historyGroupingSelector.setValue(AppPreferences.getHistoryGrouping());
            collapsePendingToggle.setSelectedInstant(AppPreferences.isCollapsePendingDefault());
            collapsePastHistoryToggle.setSelectedInstant(AppPreferences.isCollapsePastHistoryDefault());

            FeatureVisibilityConfig features = AppPreferences.getFeatureVisibility();
            for (Map.Entry<Feature, ToggleSwitch> entry : featureToggles.entrySet()) {
                entry.getValue().setSelectedInstant(features.isEnabled(entry.getKey()));
            }
            enableAllFeaturesButton.setDisable(features.isAllEnabled());

            updateCustomPresetButton();
            updateDataDirControls();
        } finally {
            syncing = false;
        }
    }

    private void loadPaletteIntoPickers(
            PaletteColors colors,
            ColorPicker accent,
            ColorPicker background,
            ColorPicker surface,
            ColorPicker stars,
            ColorPicker partTag,
            String defaultAccent,
            String defaultBg,
            String defaultSurface,
            String defaultStars,
            String defaultPartTag) {
        accent.setValue(ThemeManager.parseColor(colors.accent(), Color.web(defaultAccent)));
        background.setValue(ThemeManager.parseColor(colors.background(), Color.web(defaultBg)));
        surface.setValue(ThemeManager.parseColor(colors.surface(), Color.web(defaultSurface)));
        stars.setValue(ThemeManager.parseColor(colors.stars(), Color.web(defaultStars)));
        partTag.setValue(ThemeManager.parseColor(colors.partTag(), Color.web(defaultPartTag)));
    }
}
