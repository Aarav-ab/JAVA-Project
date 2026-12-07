package com.nagrikconnect.view;

import com.nagrikconnect.config.AppConfig;
import com.nagrikconnect.controller.NavigationController;
import com.nagrikconnect.exception.NagrikException;
import com.nagrikconnect.model.CivicModels;
import com.nagrikconnect.model.Complaint;
import com.nagrikconnect.model.User;
import com.nagrikconnect.service.CivicAdminService;
import com.nagrikconnect.service.SessionManager;
import com.nagrikconnect.util.AppUtils;
import com.nagrikconnect.util.AudioRecorderUtil;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Consolidated 3-step complaint submission wizard:
 * ComplaintStep1View (evidence + voice note),
 * ComplaintStep2View (OpenStreetMap pin selector + Nominatim reverse geocoding),
 * ComplaintStep3View (category, description, priority, smart routing preview & submission modal).
 */
public final class ComplaintWizardViews {

    private ComplaintWizardViews() {
    }

    private static VBox labeled(String text, Control control) {
        Label label = new Label(text);
        label.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
        return new VBox(4, label, control);
    }

    /**
     * Step 1 of 3: Evidence upload (Drag & drop / FileChooser + Java Sound API voice note recording up to 60s).
     */
    public static class ComplaintStep1View {

        private final NavigationController nav;
        private final Complaint.Draft draft;
        private final AudioRecorderUtil audioRecorder = new AudioRecorderUtil();
        private final BorderPane root;

        private VBox evidenceListBox;
        private Label evidenceHeading;
        private Label errorLabel;
        private File recordedVoiceFile;
        private Timeline recordingTimer;
        private int recordingSeconds = 0;

        public ComplaintStep1View(NavigationController nav) {
            this.nav = nav;
            this.draft = SessionManager.getInstance().getComplaintDraft();
            this.root = buildView();
        }

        public Parent getRoot() {
            return root;
        }

        private BorderPane buildView() {
            BorderPane pane = new BorderPane();
            pane.getStyleClass().add("blue-bg");
            pane.setTop(LayoutHelper.createCitizenHeader(nav, "file", nav::showComplaintStep1));
            pane.setBottom(LayoutHelper.createFooter());

            VBox card = new VBox(16);
            card.getStyleClass().add("card");
            card.setMaxWidth(860);
            card.setPrefWidth(860);

            Label title = new Label("File a Complaint");
            title.getStyleClass().add("heading-xl");
            Label sub = new Label("Step 1 of 3: Upload Evidence Photos or Video & Voice Note");
            sub.getStyleClass().add("text-body");

            VBox dropZone = new VBox(8);
            dropZone.getStyleClass().add("upload-zone");
            dropZone.setAlignment(Pos.CENTER);

            Label icon = new Label("⬆");
            icon.setStyle("-fx-font-size: 26px; -fx-text-fill: #002045;");
            Label dropTitle = new Label("Drag & drop photos or video here, or click to browse files");
            dropTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #002045;");
            Label dropSub = new Label("JPG, PNG, WEBP, MP4, or Audio (MAX 25MB Each)");
            dropSub.getStyleClass().add("text-muted");

            HBox tagRow = new HBox(8,
                    makeTag("📷 Photos"),
                    makeTag("🎥 Short Video"),
                    makeTag("📍 Location tagging"));
            tagRow.setAlignment(Pos.CENTER);
            dropZone.getChildren().addAll(icon, dropTitle, dropSub, tagRow);

            dropZone.setOnMouseClicked(e -> browseFiles());
            dropZone.setOnDragOver(e -> {
                if (e.getDragboard().hasFiles()) {
                    e.acceptTransferModes(TransferMode.COPY);
                    dropZone.getStyleClass().setAll("upload-zone-active");
                }
                e.consume();
            });
            dropZone.setOnDragExited(e -> dropZone.getStyleClass().setAll("upload-zone"));
            dropZone.setOnDragDropped(e -> {
                Dragboard db = e.getDragboard();
                if (db.hasFiles()) {
                    addFiles(db.getFiles());
                    e.setDropCompleted(true);
                } else {
                    e.setDropCompleted(false);
                }
                dropZone.getStyleClass().setAll("upload-zone");
                e.consume();
            });

            errorLabel = new Label();
            errorLabel.getStyleClass().add("error-banner");
            errorLabel.setWrapText(true);
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);

            evidenceHeading = new Label();
            evidenceHeading.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #002045;");
            evidenceListBox = new VBox(8);
            refreshEvidenceList();

            VBox voiceBox = buildVoiceRecorderBox();

            Button cancelBtn = new Button("← Cancel");
            cancelBtn.getStyleClass().add("btn-secondary");
            cancelBtn.setOnAction(e -> {
                cleanupAudio();
                nav.showCitizenPortal();
            });

            Button nextBtn = new Button("Next: Choose Location →");
            nextBtn.getStyleClass().add("btn-navy");
            nextBtn.setOnAction(e -> {
                if (draft.getFiles().isEmpty()) {
                    showError("Please upload at least one photo, video, or voice note before continuing.");
                    return;
                }
                cleanupAudio();
                nav.showComplaintStep2();
            });

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox actions = new HBox(12, cancelBtn, spacer, nextBtn);

            card.getChildren().addAll(
                    LayoutHelper.createStepper(1),
                    title, sub,
                    dropZone,
                    errorLabel,
                    evidenceHeading,
                    evidenceListBox,
                    voiceBox,
                    actions
            );

            StackPane wrap = new StackPane(card);
            wrap.setPadding(new Insets(26, 24, 32, 24));
            ScrollPane scroll = new ScrollPane(wrap);
            scroll.setFitToWidth(true);
            scroll.setStyle("-fx-background: #f0f3ff; -fx-background-color: #f0f3ff;");
            pane.setCenter(scroll);
            return pane;
        }

        private VBox buildVoiceRecorderBox() {
            VBox box = new VBox(8);
            box.setPadding(new Insets(14));
            box.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 8; -fx-background-radius: 8;");

            Label vTitle = new Label("Add Voice Recording (Optional)");
            vTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #002045;");
            Label vSub = new Label("Speak your issue clearly. Recording will be attached as WAV evidence (up to 60s).");
            vSub.getStyleClass().add("text-body");
            vSub.setWrapText(true);

            Label timerBadge = new Label("🔴 00:00 / 01:00");
            timerBadge.setStyle("-fx-font-weight: bold; -fx-text-fill: #ba1a1a; -fx-background-color: #ffdad6; -fx-padding: 4 8; -fx-background-radius: 4;");
            timerBadge.setVisible(false);
            timerBadge.setManaged(false);

            Button recordBtn = new Button("● Record Note (Max 60s)");
            recordBtn.getStyleClass().add("btn-secondary");

            Button stopBtn = new Button("⏹ Stop Recording");
            stopBtn.getStyleClass().add("btn-danger");
            stopBtn.setVisible(false);
            stopBtn.setManaged(false);

            Button playBtn = new Button("▶ Play Voice Note");
            playBtn.getStyleClass().add("btn-outline");
            playBtn.setVisible(false);
            playBtn.setManaged(false);

            Button deleteVoiceBtn = new Button("🗑 Delete / Re-record");
            deleteVoiceBtn.getStyleClass().add("btn-danger");
            deleteVoiceBtn.setVisible(false);
            deleteVoiceBtn.setManaged(false);

            Label voiceErr = new Label();
            voiceErr.setStyle("-fx-text-fill: #ba1a1a; -fx-font-size: 12px; -fx-font-weight: bold;");
            voiceErr.setVisible(false);
            voiceErr.setManaged(false);

            Runnable syncUi = () -> {
                boolean rec = audioRecorder.isRecording();
                boolean hasFile = recordedVoiceFile != null && recordedVoiceFile.exists();
                recordBtn.setVisible(!rec && !hasFile);
                recordBtn.setManaged(!rec && !hasFile);
                stopBtn.setVisible(rec);
                stopBtn.setManaged(rec);
                timerBadge.setVisible(rec);
                timerBadge.setManaged(rec);
                playBtn.setVisible(!rec && hasFile);
                playBtn.setManaged(!rec && hasFile);
                deleteVoiceBtn.setVisible(!rec && hasFile);
                deleteVoiceBtn.setManaged(!rec && hasFile);
                if (rec) {
                    vTitle.setText("Recording in progress...");
                } else if (hasFile) {
                    vTitle.setText("Voice Recording Attached");
                } else {
                    vTitle.setText("Add Voice Recording (Optional)");
                }
            };

            recordBtn.setOnAction(e -> {
                voiceErr.setVisible(false);
                voiceErr.setManaged(false);
                try {
                    audioRecorder.startRecording(AppConfig.getUploadDirectory());
                    recordingSeconds = 0;
                    timerBadge.setText("🔴 00:00 / 01:00");
                    recordingTimer = new Timeline(new KeyFrame(Duration.seconds(1), ev -> {
                        recordingSeconds++;
                        timerBadge.setText(String.format("🔴 00:%02d / 01:00", recordingSeconds));
                        if (recordingSeconds >= 60) {
                            stopBtn.fire();
                        }
                    }));
                    recordingTimer.setCycleCount(60);
                    recordingTimer.play();
                    syncUi.run();
                } catch (Exception ex) {
                    voiceErr.setText("⚠ Microphone unavailable: " + ex.getMessage());
                    voiceErr.setVisible(true);
                    voiceErr.setManaged(true);
                }
            });

            stopBtn.setOnAction(e -> {
                if (recordingTimer != null) {
                    recordingTimer.stop();
                }
                recordedVoiceFile = audioRecorder.stopRecording();
                if (recordedVoiceFile != null && recordedVoiceFile.exists()) {
                    addFiles(List.of(recordedVoiceFile));
                }
                syncUi.run();
            });

            playBtn.setOnAction(e -> {
                if (recordedVoiceFile != null && recordedVoiceFile.exists()) {
                    try {
                        playBtn.setDisable(true);
                        audioRecorder.playWav(recordedVoiceFile, () ->
                                javafx.application.Platform.runLater(() -> playBtn.setDisable(false)));
                    } catch (Exception ex) {
                        playBtn.setDisable(false);
                        voiceErr.setText("⚠ Unable to play audio: " + ex.getMessage());
                        voiceErr.setVisible(true);
                        voiceErr.setManaged(true);
                    }
                }
            });

            deleteVoiceBtn.setOnAction(e -> {
                audioRecorder.stopPlayback();
                if (recordedVoiceFile != null) {
                    draft.getFiles().remove(recordedVoiceFile);
                    recordedVoiceFile = null;
                    refreshEvidenceList();
                }
                syncUi.run();
            });

            HBox row = new HBox(12,
                    new Label("🎙"),
                    new VBox(2, vTitle, vSub),
                    new Region(),
                    timerBadge, recordBtn, stopBtn, playBtn, deleteVoiceBtn);
            row.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(row.getChildren().get(2), Priority.ALWAYS);
            ((Label) row.getChildren().get(0)).setStyle("-fx-font-size: 20px; -fx-background-color: #002045; -fx-text-fill: white; -fx-padding: 8 11; -fx-background-radius: 20;");

            box.getChildren().addAll(row, voiceErr);
            return box;
        }

        private void browseFiles() {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Select Complaint Evidence");
            chooser.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("Supported Media (JPG, PNG, WEBP, MP4, Audio)",
                            "*.jpg", "*.jpeg", "*.png", "*.webp", "*.mp4", "*.wav", "*.mp3", "*.ogg", "*.m4a"),
                    new FileChooser.ExtensionFilter("All Files", "*.*")
            );
            List<File> selected = chooser.showOpenMultipleDialog(nav.getPrimaryStage());
            if (selected != null && !selected.isEmpty()) {
                addFiles(selected);
            }
        }

        private void addFiles(List<File> incoming) {
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
            StringBuilder errs = new StringBuilder();

            for (File file : incoming) {
                if (draft.getFiles().size() >= AppConfig.MAX_UPLOAD_FILES) {
                    errs.append("Maximum ").append(AppConfig.MAX_UPLOAD_FILES).append(" evidence files allowed. ");
                    break;
                }
                try {
                    nav.getComplaintService().detectMimeType(file);
                    boolean duplicate = draft.getFiles().stream().anyMatch(f -> f.getAbsolutePath().equals(file.getAbsolutePath()));
                    if (!duplicate) {
                        draft.getFiles().add(file);
                    }
                } catch (NagrikException.FileStorageException ex) {
                    errs.append(ex.getMessage()).append(" ");
                }
            }
            if (errs.length() > 0) {
                showError(errs.toString().trim());
            }
            refreshEvidenceList();
        }

        private void refreshEvidenceList() {
            int count = draft.getFiles().size();
            evidenceHeading.setText("Attached Evidence (" + count + (count == 1 ? " file)" : " files)"));
            evidenceListBox.getChildren().clear();

            if (count == 0) {
                Label empty = new Label("Your selected photos, videos, or voice notes will appear here.");
                empty.getStyleClass().add("text-muted");
                empty.setPadding(new Insets(10));
                empty.setStyle("-fx-background-color: #f9f9ff; -fx-border-color: #dee8ff; -fx-border-radius: 8; -fx-background-radius: 8;");
                empty.setMaxWidth(Double.MAX_VALUE);
                evidenceListBox.getChildren().add(empty);
                return;
            }

            for (int i = 0; i < count; i++) {
                final int idx = i;
                File file = draft.getFiles().get(i);
                HBox row = new HBox(12);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(8, 12, 8, 12));
                row.setStyle("-fx-background-color: #ffffff; -fx-border-color: #dee8ff; -fx-border-radius: 8; -fx-background-radius: 8;");

                String lower = file.getName().toLowerCase();
                if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")) {
                    ImageView iv = new ImageView(new Image(file.toURI().toString(), 48, 48, true, true));
                    iv.setFitWidth(44);
                    iv.setFitHeight(44);
                    row.getChildren().add(iv);
                } else {
                    Label ico = new Label(lower.endsWith(".wav") || lower.endsWith(".mp3") ? "🎙️" : "🎥");
                    ico.setStyle("-fx-font-size: 20px;");
                    row.getChildren().add(ico);
                }

                VBox info = new VBox(2);
                Label name = new Label(file.getName());
                name.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");
                String sizeStr = file.length() >= 1024 * 1024
                        ? String.format("%.1f MB", file.length() / (1024.0 * 1024.0))
                        : Math.max(1, file.length() / 1024) + " KB";
                Label sizeLbl = new Label(sizeStr);
                sizeLbl.getStyleClass().add("text-muted");
                info.getChildren().addAll(name, sizeLbl);

                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);

                Button removeBtn = new Button("✕");
                removeBtn.getStyleClass().add("btn-danger");
                removeBtn.setOnAction(e -> {
                    if (file.equals(recordedVoiceFile)) {
                        recordedVoiceFile = null;
                    }
                    draft.getFiles().remove(idx);
                    refreshEvidenceList();
                });

                row.getChildren().addAll(info, sp, removeBtn);
                evidenceListBox.getChildren().add(row);
            }
        }

        private void showError(String msg) {
            errorLabel.setText("⚠  " + msg);
            errorLabel.setVisible(true);
            errorLabel.setManaged(true);
        }

        private void cleanupAudio() {
            if (recordingTimer != null) recordingTimer.stop();
            if (audioRecorder.isRecording()) audioRecorder.stopRecording();
            audioRecorder.stopPlayback();
        }

        private static Label makeTag(String text) {
            Label l = new Label(text);
            l.setStyle("-fx-background-color: #ffffff; -fx-border-color: #dee8ff; -fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 3 8; -fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #43474e;");
            return l;
        }
    }

    /**
     * Step 2 of 3: Pure-JavaFX interactive OpenStreetMap tile pin selector, Nominatim reverse geocoding,
     * street address, 6-digit PIN code, and landmark directions.
     */
    public static class ComplaintStep2View {

        private static final int TILE_SIZE = 256;
        private static final int MAP_WIDTH = 768;
        private static final int MAP_HEIGHT = 280;

        private final NavigationController nav;
        private final Complaint.Draft draft;
        private final BorderPane root;

        private double currentLat;
        private double currentLon;
        private int zoomLevel = 15;
        private long renderGeneration = 0;

        private TextField addressField;
        private TextField pinField;
        private TextField landmarkField;
        private Label coordChip;
        private Label gpsStatusLabel;
        private Pane mapCanvas;

        public ComplaintStep2View(NavigationController nav) {
            this.nav = nav;
            this.draft = SessionManager.getInstance().getComplaintDraft();
            User u = SessionManager.getInstance().getCurrentUser();
            if (draft.getAddress().isBlank() && u != null && u.getAddress() != null) {
                draft.setAddress(u.getAddress());
                if (u.getPincode() != null) {
                    draft.setPinCode(u.getPincode());
                }
            }
            this.currentLat = draft.getLatitude() != null ? draft.getLatitude() : 30.3533;
            this.currentLon = draft.getLongitude() != null ? draft.getLongitude() : 76.3583;
            this.root = buildView();
        }

        public Parent getRoot() {
            return root;
        }

        private BorderPane buildView() {
            BorderPane pane = new BorderPane();
            pane.getStyleClass().add("blue-bg");
            pane.setTop(LayoutHelper.createCitizenHeader(nav, "file", nav::showComplaintStep2));
            pane.setBottom(LayoutHelper.createFooter());

            VBox card = new VBox(16);
            card.getStyleClass().add("card");
            card.setMaxWidth(860);
            card.setPrefWidth(860);

            Label title = new Label("File a Complaint");
            title.getStyleClass().add("heading-xl");
            Label sub = new Label("Step 2 of 3: Pinpoint Grievance Location");
            sub.getStyleClass().add("text-body");

            Button gpsBtn = new Button("📍 Use GPS / Auto-Detect Ward Location");
            gpsBtn.getStyleClass().add("btn-amber");
            gpsBtn.setOnAction(e -> handleCoordinateSelected(30.3533, 76.3583));

            Button zoomInBtn = new Button("＋");
            zoomInBtn.getStyleClass().add("btn-outline");
            zoomInBtn.setOnAction(e -> {
                if (zoomLevel < 18) {
                    zoomLevel++;
                    renderMapTiles();
                }
            });

            Button zoomOutBtn = new Button("－");
            zoomOutBtn.getStyleClass().add("btn-outline");
            zoomOutBtn.setOnAction(e -> {
                if (zoomLevel > 12) {
                    zoomLevel--;
                    renderMapTiles();
                }
            });

            coordChip = new Label(String.format("Lat: %.4f°, Lon: %.4f°", currentLat, currentLon));
            coordChip.setStyle("-fx-background-color: #e7eeff; -fx-text-fill: #002045; -fx-font-weight: bold; -fx-font-size: 12px; -fx-padding: 6 12; -fx-background-radius: 8;");

            HBox controlsRow = new HBox(10, gpsBtn, new Region(), zoomOutBtn, zoomInBtn, coordChip);
            controlsRow.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(controlsRow.getChildren().get(1), Priority.ALWAYS);

            mapCanvas = new Pane();
            mapCanvas.setPrefSize(MAP_WIDTH, MAP_HEIGHT);
            mapCanvas.setMinHeight(MAP_HEIGHT);
            mapCanvas.setMaxHeight(MAP_HEIGHT);
            mapCanvas.setClip(new Rectangle(MAP_WIDTH, MAP_HEIGHT));
            mapCanvas.setStyle("-fx-background-color: #e7eeff; -fx-border-color: #dee8ff; -fx-border-radius: 10; -fx-background-radius: 10; -fx-cursor: crosshair;");
            mapCanvas.setOnMouseClicked(e -> {
                double clickX = e.getX();
                double clickY = e.getY();
                double centerTileX = lonToTileX(currentLon, zoomLevel);
                double centerTileY = latToTileY(currentLat, zoomLevel);
                double clickedTileX = centerTileX + (clickX - MAP_WIDTH / 2.0) / TILE_SIZE;
                double clickedTileY = centerTileY + (clickY - MAP_HEIGHT / 2.0) / TILE_SIZE;
                double newLon = tileXToLon(clickedTileX, zoomLevel);
                double newLat = tileYToLat(clickedTileY, zoomLevel);
                handleCoordinateSelected(newLat, newLon);
            });
            renderMapTiles();

            Label mapHint = new Label("Click anywhere on the street map above to reposition the pin and auto-fill the street address.");
            mapHint.getStyleClass().add("text-muted");

            VBox addrBox = new VBox(12);
            addrBox.setPadding(new Insets(16));
            addrBox.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 10; -fx-background-radius: 10;");

            Label addrTitle = new Label("📌 Verified Address Details");
            addrTitle.getStyleClass().add("heading-md");

            addressField = new TextField(draft.getAddress());
            addressField.setPromptText("Enter street address, ward, and locality");
            addressField.textProperty().addListener((o, ov, nv) -> draft.setAddress(nv));

            pinField = new TextField(draft.getPinCode());
            pinField.setPromptText("6-digit PIN code (e.g. 560038)");
            pinField.textProperty().addListener((o, ov, nv) -> {
                String digits = nv.replaceAll("\\D", "");
                if (digits.length() > 6) digits = digits.substring(0, 6);
                if (!digits.equals(nv)) pinField.setText(digits);
                draft.setPinCode(digits);
            });

            landmarkField = new TextField(draft.getLandmark());
            landmarkField.setPromptText("Visible markers to help the field team locate the issue");
            landmarkField.textProperty().addListener((o, ov, nv) -> draft.setLandmark(nv));

            addrBox.getChildren().addAll(
                    addrTitle,
                    labeled("Landmark / Street Address *", addressField),
                    labeled("PIN Code *", pinField),
                    labeled("Additional Landmark / Directions for Field Engineer", landmarkField)
            );

            gpsStatusLabel = new Label();
            gpsStatusLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #002045;");
            gpsStatusLabel.setVisible(false);
            gpsStatusLabel.setManaged(false);

            Button backBtn = new Button("← Back to Step 1");
            backBtn.getStyleClass().add("btn-secondary");
            backBtn.setOnAction(e -> nav.showComplaintStep1());

            Button nextBtn = new Button("Next: Enter Details & Description →");
            nextBtn.getStyleClass().add("btn-navy");
            nextBtn.setOnAction(e -> continueToStep3());

            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            HBox actions = new HBox(12, backBtn, sp, nextBtn);

            card.getChildren().addAll(
                    LayoutHelper.createStepper(2),
                    title, sub,
                    controlsRow,
                    mapCanvas,
                    mapHint,
                    addrBox,
                    gpsStatusLabel,
                    actions
            );

            StackPane wrap = new StackPane(card);
            wrap.setPadding(new Insets(26, 24, 32, 24));
            ScrollPane scroll = new ScrollPane(wrap);
            scroll.setFitToWidth(true);
            scroll.setStyle("-fx-background: #f0f3ff; -fx-background-color: #f0f3ff;");
            pane.setCenter(scroll);
            return pane;
        }

        private void renderMapTiles() {
            final long generation = ++renderGeneration;
            mapCanvas.getChildren().clear();

            for (int gx = 0; gx < MAP_WIDTH; gx += 64) {
                Line vl = new Line(gx, 0, gx, MAP_HEIGHT);
                vl.setStroke(Color.web("#d8e3fb"));
                mapCanvas.getChildren().add(vl);
            }
            for (int gy = 0; gy < MAP_HEIGHT; gy += 64) {
                Line hl = new Line(0, gy, MAP_WIDTH, gy);
                hl.setStroke(Color.web("#d8e3fb"));
                mapCanvas.getChildren().add(hl);
            }

            double exactTileX = lonToTileX(currentLon, zoomLevel);
            double exactTileY = latToTileY(currentLat, zoomLevel);
            int centerTileX = (int) Math.floor(exactTileX);
            int centerTileY = (int) Math.floor(exactTileY);

            double offsetX = MAP_WIDTH / 2.0 - (exactTileX - centerTileX) * TILE_SIZE;
            double offsetY = MAP_HEIGHT / 2.0 - (exactTileY - centerTileY) * TILE_SIZE;
            int maxTile = (1 << zoomLevel);

            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    int tx = ((centerTileX + dx) % maxTile + maxTile) % maxTile;
                    int ty = centerTileY + dy;
                    if (ty < 0 || ty >= maxTile) continue;

                    double px = offsetX + dx * TILE_SIZE;
                    double py = offsetY + dy * TILE_SIZE;
                    if (px + TILE_SIZE < 0 || px > MAP_WIDTH || py + TILE_SIZE < 0 || py > MAP_HEIGHT) continue;

                    ImageView iv = new ImageView();
                    iv.setFitWidth(TILE_SIZE);
                    iv.setFitHeight(TILE_SIZE);
                    iv.setLayoutX(px);
                    iv.setLayoutY(py);
                    mapCanvas.getChildren().add(iv);

                    nav.getCivicAdminService().fetchMapTileAsync(zoomLevel, tx, ty)
                            .thenAccept(bytes -> {
                                if (bytes == null || bytes.length == 0) return;
                                Runnable applyImage = () -> {
                                    if (generation == renderGeneration) {
                                        iv.setImage(new Image(new ByteArrayInputStream(bytes)));
                                    }
                                };
                                if (Platform.isFxApplicationThread()) {
                                    applyImage.run();
                                } else {
                                    Platform.runLater(applyImage);
                                }
                            });
                }
            }

            Circle halo = new Circle(MAP_WIDTH / 2.0, MAP_HEIGHT / 2.0, 14, Color.rgb(0, 32, 69, 0.22));
            Circle pin = new Circle(MAP_WIDTH / 2.0, MAP_HEIGHT / 2.0, 7, Color.web("#ba1a1a"));
            pin.setStroke(Color.WHITE);
            pin.setStrokeWidth(2.5);

            Label overlayChip = new Label("🗺️ Street Map (Zoom " + zoomLevel + ") • © OpenStreetMap");
            overlayChip.setLayoutX(10);
            overlayChip.setLayoutY(10);
            overlayChip.setStyle("-fx-background-color: rgba(255,255,255,0.92); -fx-text-fill: #002045; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 4 10; -fx-background-radius: 6;");

            mapCanvas.getChildren().addAll(halo, pin, overlayChip);
        }

        private void handleCoordinateSelected(double lat, double lon) {
            currentLat = lat;
            currentLon = lon;
            draft.setLatitude(lat);
            draft.setLongitude(lon);
            coordChip.setText(String.format("Lat: %.4f°, Lon: %.4f°", lat, lon));
            renderMapTiles();
            showStatus("Updating address for selected location...");

            nav.runAsync(() -> nav.getCivicAdminService().reverseGeocode(lat, lon),
                    (CivicAdminService.GeocodingResult res) -> {
                        if (res.address() != null && !res.address().isBlank()) {
                            addressField.setText(res.address());
                            draft.setAddress(res.address());
                        }
                        if (res.pinCode() != null && !res.pinCode().isBlank()) {
                            pinField.setText(res.pinCode());
                            draft.setPinCode(res.pinCode());
                        }
                        showStatus(res.address() != null && !res.address().isBlank()
                                ? "✓ Location and address updated."
                                : "Location selected. Please enter the street address manually.");
                    },
                    err -> showStatus("Location pinned. Please verify the address and PIN code manually."));
        }

        private void continueToStep3() {
            if (addressField.getText().trim().isEmpty()) {
                showStatus("⚠ Please enter a street address.");
                return;
            }
            if (!AppUtils.isValidPincode(pinField.getText())) {
                showStatus("⚠ Please enter a valid 6-digit PIN code.");
                return;
            }
            draft.setAddress(addressField.getText().trim());
            draft.setPinCode(pinField.getText().trim());
            draft.setLandmark(landmarkField.getText().trim());
            draft.setLatitude(currentLat);
            draft.setLongitude(currentLon);
            nav.showComplaintStep3();
        }

        private void showStatus(String msg) {
            gpsStatusLabel.setText(msg);
            gpsStatusLabel.setVisible(true);
            gpsStatusLabel.setManaged(true);
        }

        private static double lonToTileX(double lon, int zoom) {
            return (lon + 180.0) / 360.0 * (1 << zoom);
        }

        private static double latToTileY(double lat, int zoom) {
            double rad = Math.toRadians(lat);
            return (1.0 - Math.log(Math.tan(rad) + 1.0 / Math.cos(rad)) / Math.PI) / 2.0 * (1 << zoom);
        }

        private static double tileXToLon(double x, int zoom) {
            return x / (1 << zoom) * 360.0 - 180.0;
        }

        private static double tileYToLat(double y, int zoom) {
            double n = Math.PI - 2.0 * Math.PI * y / (1 << zoom);
            return Math.toDegrees(Math.atan(0.5 * (Math.exp(n) - Math.exp(-n))));
        }
    }

    /**
     * Step 3 of 3: Select complaint category, description (1000 chars), priority/SLA level,
     * smart routing preview, and final submission with Official Reference confirmation modal.
     */
    public static class ComplaintStep3View {

        private static final Map<String, String> CATEGORIES = new LinkedHashMap<>();
        static {
            CATEGORIES.put("Pothole / Road", "🕳️");
            CATEGORIES.put("Garbage / Waste", "🗑️");
            CATEGORIES.put("Streetlight", "💡");
            CATEGORIES.put("Drainage / Water", "💧");
        }

        private final NavigationController nav;
        private final Complaint.Draft draft;
        private final BorderPane root;

        private final Map<String, VBox> categoryCards = new LinkedHashMap<>();
        private final Map<Complaint.Priority, VBox> priorityCards = new LinkedHashMap<>();
        private Label routingPreviewLabel;

        public ComplaintStep3View(NavigationController nav) {
            this.nav = nav;
            this.draft = SessionManager.getInstance().getComplaintDraft();
            this.root = buildView();
        }

        public Parent getRoot() {
            return root;
        }

        private BorderPane buildView() {
            BorderPane pane = new BorderPane();
            pane.getStyleClass().add("blue-bg");
            pane.setTop(LayoutHelper.createCitizenHeader(nav, "file", nav::showComplaintStep3));
            pane.setBottom(LayoutHelper.createFooter());

            VBox card = new VBox(16);
            card.getStyleClass().add("card");
            card.setMaxWidth(860);
            card.setPrefWidth(860);

            Label title = new Label("File a Complaint");
            title.getStyleClass().add("heading-xl");
            Label sub = new Label("Step 3 of 3: Confirm Complaint Type, Description & Final Submission");
            sub.getStyleClass().add("text-body");

            Label catHdr = new Label("Choose Type of Complaint");
            catHdr.getStyleClass().add("heading-md");

            HBox catGrid = new HBox(12);
            for (Map.Entry<String, String> entry : CATEGORIES.entrySet()) {
                String name = entry.getKey();
                String icon = entry.getValue();
                VBox cCard = new VBox(6);
                cCard.setAlignment(Pos.CENTER);
                cCard.setPadding(new Insets(14));
                HBox.setHgrow(cCard, javafx.scene.layout.Priority.ALWAYS);
                cCard.setMaxWidth(Double.MAX_VALUE);

                Label icoLbl = new Label(icon);
                icoLbl.setStyle("-fx-font-size: 22px;");
                Label nameLbl = new Label(name);
                nameLbl.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #002045;");
                cCard.getChildren().addAll(icoLbl, nameLbl);
                cCard.setOnMouseClicked(e -> {
                    draft.setComplaintType(name);
                    refreshSelections();
                });
                categoryCards.put(name, cCard);
                catGrid.getChildren().add(cCard);
            }

            Label descHdr = new Label("Grievance Description");
            descHdr.getStyleClass().add("heading-md");
            Label charCounter = new Label(draft.getDescription().length() + "/1000 characters");
            charCounter.getStyleClass().add("text-muted");

            TextArea descArea = new TextArea(draft.getDescription());
            descArea.setPromptText("Describe the problem, its exact circumstances, and its impact...");
            descArea.setPrefRowCount(4);
            descArea.setWrapText(true);
            descArea.textProperty().addListener((obs, ov, nv) -> {
                if (nv.length() > 1000) {
                    descArea.setText(nv.substring(0, 1000));
                    return;
                }
                draft.setDescription(nv);
                charCounter.setText(nv.length() + "/1000 characters");
                updateRoutingHint();
            });

            routingPreviewLabel = new Label();
            routingPreviewLabel.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 8 12; -fx-font-size: 12px; -fx-text-fill: #002045;");
            routingPreviewLabel.setWrapText(true);
            routingPreviewLabel.setMaxWidth(Double.MAX_VALUE);
            updateRoutingHint();

            Label prioHdr = new Label("Priority & Urgency Level");
            prioHdr.getStyleClass().add("heading-md");

            HBox prioGrid = new HBox(12);
            for (Complaint.Priority p : Complaint.Priority.values()) {
                VBox pCard = new VBox(4);
                HBox.setHgrow(pCard, javafx.scene.layout.Priority.ALWAYS);
                pCard.setMaxWidth(Double.MAX_VALUE);
                Label pTitle = new Label(p == Complaint.Priority.URGENT ? "Urgent" : p.getLabel() + " Priority");
                pTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #002045;");
                Label pSub = new Label(p.getDescription());
                pSub.getStyleClass().add("text-body");
                pCard.getChildren().addAll(pTitle, pSub);
                pCard.setOnMouseClicked(e -> {
                    draft.setPriority(p);
                    refreshSelections();
                });
                priorityCards.put(p, pCard);
                prioGrid.getChildren().add(pCard);
            }
            refreshSelections();

            Label errorLabel = new Label();
            errorLabel.getStyleClass().add("error-banner");
            errorLabel.setWrapText(true);
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);

            Button backBtn = new Button("← Back to Step 2");
            backBtn.getStyleClass().add("btn-secondary");
            backBtn.setOnAction(e -> nav.showComplaintStep2());

            Button submitBtn = new Button("Submit Complaint");
            submitBtn.getStyleClass().add("btn-navy");
            submitBtn.setOnAction(e -> {
                errorLabel.setVisible(false);
                errorLabel.setManaged(false);
                if (descArea.getText().trim().isEmpty()) {
                    errorLabel.setText("⚠  Please enter a description of the complaint.");
                    errorLabel.setVisible(true);
                    errorLabel.setManaged(true);
                    return;
                }
                draft.setDescription(descArea.getText().trim());
                submitBtn.setDisable(true);
                submitBtn.setText("Submitting...");

                nav.runAsync(() -> {
                    try {
                        return nav.getComplaintService().submitComplaint(
                                draft, SessionManager.getInstance().getCurrentUser());
                    } catch (NagrikException ex) {
                        throw new RuntimeException(ex.getMessage(), ex);
                    }
                }, (Complaint saved) -> {
                    submitBtn.setDisable(false);
                    submitBtn.setText("Submit Complaint");
                    showConfirmationModal(saved);
                }, err -> {
                    submitBtn.setDisable(false);
                    submitBtn.setText("Submit Complaint");
                    String msg = err.getCause() != null ? err.getCause().getMessage() : err.getMessage();
                    errorLabel.setText("⚠  " + msg);
                    errorLabel.setVisible(true);
                    errorLabel.setManaged(true);
                });
            });

            Region sp = new Region();
            HBox.setHgrow(sp, javafx.scene.layout.Priority.ALWAYS);
            HBox actions = new HBox(12, backBtn, sp, submitBtn);

            card.getChildren().addAll(
                    LayoutHelper.createStepper(3),
                    title, sub,
                    new VBox(8, catHdr, catGrid),
                    new VBox(6, descHdr, descArea, charCounter, routingPreviewLabel),
                    new VBox(8, prioHdr, prioGrid),
                    errorLabel,
                    actions
            );

            StackPane wrap = new StackPane(card);
            wrap.setPadding(new Insets(26, 24, 32, 24));
            ScrollPane scroll = new ScrollPane(wrap);
            scroll.setFitToWidth(true);
            scroll.setStyle("-fx-background: #f0f3ff; -fx-background-color: #f0f3ff;");
            pane.setCenter(scroll);
            return pane;
        }

        private void refreshSelections() {
            for (Map.Entry<String, VBox> entry : categoryCards.entrySet()) {
                boolean sel = entry.getKey().equals(draft.getComplaintType());
                entry.getValue().getStyleClass().setAll(sel ? "option-card-selected" : "option-card");
            }
            for (Map.Entry<Complaint.Priority, VBox> entry : priorityCards.entrySet()) {
                boolean sel = entry.getKey() == draft.getPriority();
                entry.getValue().getStyleClass().setAll(sel ? "option-card-selected" : "option-card");
            }
            updateRoutingHint();
        }

        private void updateRoutingHint() {
            CivicModels.RoutingSuggestion s = nav.getRoutingService().recommendDepartment(
                    draft.getComplaintType(), draft.getDescription(), draft.getComplaintType());
            routingPreviewLabel.setText("🧭 Auto-Routing Target: " + s.getDepartmentName()
                    + " • " + s.getReason());
        }

        private void showConfirmationModal(Complaint saved) {
            Stage modal = new Stage();
            modal.initOwner(nav.getPrimaryStage());
            modal.initModality(Modality.APPLICATION_MODAL);
            modal.setTitle("Complaint Submitted Successfully!");

            VBox box = new VBox(14);
            box.setPadding(new Insets(26));
            box.setPrefWidth(520);
            box.setAlignment(Pos.CENTER);
            box.setStyle("-fx-background-color: #ffffff;");

            Label check = new Label("✓");
            check.setMinSize(54, 54);
            check.setMaxSize(54, 54);
            check.setAlignment(Pos.CENTER);
            check.setStyle("-fx-background-color: #dcfce7; -fx-text-fill: #2e7d32; -fx-font-size: 24px; -fx-font-weight: bold; -fx-background-radius: 27;");

            Label h2 = new Label("Complaint Submitted Successfully!");
            h2.getStyleClass().add("heading-lg");

            Label intro = new Label("Your civic complaint has been registered in SQLite and routed to the relevant municipal department.");
            intro.getStyleClass().add("text-body");
            intro.setWrapText(true);
            intro.setAlignment(Pos.CENTER);

            VBox refCard = new VBox(6);
            refCard.setPadding(new Insets(14));
            refCard.setMaxWidth(Double.MAX_VALUE);
            refCard.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 10; -fx-background-radius: 10;");

            Label refLbl = new Label("OFFICIAL COMPLAINT REFERENCE NUMBER");
            refLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #74777f;");
            Label refId = new Label(saved.getId());
            refId.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #002045;");

            refCard.getChildren().addAll(
                    refLbl, refId,
                    new Label("Category: " + saved.getComplaintType()),
                    new Label("Routed Department: " + (saved.getDepartment() != null ? saved.getDepartment().getName() : "PWD")),
                    new Label("Priority: " + saved.getPriority().getLabel()),
                    new Label("Location: " + saved.getAddress() + " (PIN: " + saved.getPinCode() + ")"),
                    new Label("Attachments: " + saved.getAttachments().size() + " file(s)"),
                    new Label("Description: " + saved.getDescription())
            );

            Button trackBtn = new Button("Track Complaint →");
            trackBtn.getStyleClass().add("btn-navy");
            trackBtn.setMaxWidth(Double.MAX_VALUE);
            trackBtn.setOnAction(e -> {
                draft.reset();
                modal.close();
                nav.showComplaintsLog();
            });

            box.getChildren().addAll(check, h2, intro, refCard, trackBtn);
            Scene scene = new Scene(box);
            var css = getClass().getResource("/css/styles.css");
            if (css != null) scene.getStylesheets().add(css.toExternalForm());
            modal.setScene(scene);
            modal.showAndWait();
        }
    }
}
