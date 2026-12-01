package com.example.voiceassistant.ui;

import com.example.voiceassistant.domain.Message;
import com.example.voiceassistant.domain.Role;
import com.example.voiceassistant.ui.widgets.TypingIndicator;
import com.example.voiceassistant.ui.widgets.WaveformBars;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.prefs.Preferences;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.value.ObservableBooleanValue;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/**
 * The chat window. It only displays state from {@link ChatViewModel} and forwards user actions to it.
 * All colours live in app.css; this class just adds style classes, so a theme is a CSS change.
 */
public final class ChatView extends BorderPane {

    private static final String LIGHT_CLASS = "light";
    private static final String THEME_KEY = "theme";
    private static final double CONTENT_WIDTH = 860;
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("h:mm a").withZone(ZoneId.systemDefault());
    private static final List<String> SUGGESTIONS = List.of(
            "Explain how a neural network learns",
            "Help me write a polite follow-up email",
            "Quiz me on Java basics",
            "Tell me something interesting");

    private final ChatViewModel viewModel;
    private final Preferences preferences = Preferences.userNodeForPackage(ChatView.class);

    private final VBox messageBox = new VBox(14);
    private final ScrollPane scrollPane = new ScrollPane();
    private final TextArea input = new TextArea();
    private final HBox inputPill = new HBox(8);
    private final Button sendButton = new Button();
    private final Button micButton = new Button();
    private final Region micIcon = icon("icon-mic");
    private final Button cancelButton = new Button("Cancel");
    private final Button retryButton = new Button("Retry");
    private final ToggleButton readAloudToggle = new ToggleButton("Read aloud");
    private final Button themeButton = new Button();
    private final Region themeIcon = icon("icon-sun");
    private final Label statusLabel = new Label();
    private final ProgressIndicator spinner = new ProgressIndicator();
    private final WaveformBars waveform = new WaveformBars();
    private final TypingIndicator typingIndicator = new TypingIndicator();
    private final HBox typingRow = new HBox(10);

    private final DropShadow micGlow = new DropShadow(8, Color.web("#f43f5e", 0.85));
    private final Timeline micPulse = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(micGlow.radiusProperty(), 6, Interpolator.EASE_BOTH)),
            new KeyFrame(Duration.millis(750), new KeyValue(micGlow.radiusProperty(), 26, Interpolator.EASE_BOTH)));

    /** True while recording, transcribing or waiting for an answer. Speech buttons are disabled then. */
    private BooleanBinding busy;

    /**
     * @param providerLabel which AI is connected, shown in the header pill
     * @param setupHint     a problem to show in a banner (for example a missing key), or null
     * @param voiceNotice   tells the user where their voice recording goes
     */
    public ChatView(ChatViewModel viewModel, String providerLabel, String setupHint, String voiceNotice) {
        this.viewModel = viewModel;
        getStyleClass().add("chat-view");

        micPulse.setAutoReverse(true);
        micPulse.setCycleCount(Animation.INDEFINITE);

        setTop(buildHeader(providerLabel, setupHint));
        setCenter(buildCenter());
        setBottom(buildFooter(voiceNotice));

        buildTypingRow();
        bindToViewModel();
        applyTheme("light".equals(readSavedTheme()));
    }

    // ---------- layout ----------

    private VBox buildHeader(String providerLabel, String setupHint) {
        StackPane logo = logo("logo-small");

        Label title = new Label("Voice AI Assistant");
        title.getStyleClass().add("header-title");
        Label tagline = new Label("Talk or type. Answers can be read aloud.");
        tagline.getStyleClass().add("header-tagline");
        VBox titles = new VBox(1, title, tagline);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        boolean live = setupHint == null;
        Circle dot = new Circle(4);
        dot.getStyleClass().add("pill-dot");
        Label providerText = new Label(providerLabel);
        providerText.getStyleClass().add("pill-text");
        HBox pill = new HBox(7, dot, providerText);
        pill.setAlignment(Pos.CENTER_LEFT);
        pill.getStyleClass().addAll("status-pill", live ? "pill-live" : "pill-mock");

        readAloudToggle.getStyleClass().add("header-toggle");
        readAloudToggle.setGraphic(icon("icon-speaker"));
        readAloudToggle.setTooltip(new Tooltip("Read every new answer aloud automatically"));

        themeButton.getStyleClass().add("icon-button");
        themeButton.setGraphic(themeIcon);
        themeButton.setTooltip(new Tooltip("Switch between dark and light"));

        HBox bar = new HBox(12, logo, titles, spacer, pill, readAloudToggle, themeButton);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("header");

        VBox header = new VBox(bar);
        if (setupHint != null) {
            Label hint = new Label(setupHint);
            hint.setWrapText(true);
            hint.getStyleClass().add("hint-text");
            HBox banner = new HBox(hint);
            banner.getStyleClass().add("hint-banner");
            header.getChildren().add(banner);
        }
        return header;
    }

    private StackPane buildCenter() {
        messageBox.getStyleClass().add("message-box");
        messageBox.setMaxWidth(CONTENT_WIDTH);

        StackPane column = new StackPane(messageBox);
        column.setAlignment(Pos.TOP_CENTER);
        column.getStyleClass().add("message-column");

        scrollPane.setContent(column);
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.getStyleClass().add("message-scroll");
        // Keep the newest message in view whenever the content grows.
        messageBox.heightProperty().addListener((obs, oldValue, newValue) -> scrollPane.setVvalue(1.0));

        VBox welcome = buildWelcome();
        welcome.visibleProperty().bind(Bindings.isEmpty(viewModel.messages()));

        return new StackPane(scrollPane, welcome);
    }

    private VBox buildWelcome() {
        Label title = new Label("How can I help you today?");
        title.getStyleClass().add("welcome-title");
        Label subtitle = new Label("Type a message, or press the microphone and just talk.");
        subtitle.getStyleClass().add("welcome-subtitle");

        FlowPane chips = new FlowPane(10, 10);
        chips.setAlignment(Pos.CENTER);
        chips.setMaxWidth(640);
        for (String suggestion : SUGGESTIONS) {
            Button chip = new Button(suggestion);
            chip.getStyleClass().add("suggestion-chip");
            chip.setOnAction(e -> {
                viewModel.draftProperty().set(suggestion);
                viewModel.sendDraft();
            });
            chips.getChildren().add(chip);
        }

        VBox welcome = new VBox(14, logo("logo-large"), title, subtitle, chips);
        welcome.setAlignment(Pos.CENTER);
        welcome.setPadding(new Insets(24));
        welcome.setPickOnBounds(false);
        return welcome;
    }

    private StackPane buildFooter(String voiceNotice) {
        spinner.setPrefSize(16, 16);
        spinner.setMaxSize(16, 16);
        statusLabel.getStyleClass().add("status-label");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        retryButton.getStyleClass().add("ghost-button");
        cancelButton.getStyleClass().add("ghost-button");
        HBox statusRow = new HBox(10, waveform, spinner, statusLabel, spacer, retryButton, cancelButton);
        statusRow.setAlignment(Pos.CENTER_LEFT);
        statusRow.setMinHeight(28);
        statusRow.getStyleClass().add("status-row");

        input.setPromptText("Message the assistant…");
        input.setWrapText(true);
        input.setPrefRowCount(1);
        input.getStyleClass().add("chat-input");
        HBox.setHgrow(input, Priority.ALWAYS);

        micButton.getStyleClass().add("round-button");
        micButton.getStyleClass().add("mic-button");
        micButton.setGraphic(micIcon);
        micButton.setTooltip(new Tooltip(voiceNotice));
        sendButton.getStyleClass().addAll("round-button", "send-button");
        sendButton.setGraphic(icon("icon-send"));
        sendButton.setTooltip(new Tooltip("Send (Enter)"));

        inputPill.getChildren().addAll(input, micButton, sendButton);
        inputPill.setAlignment(Pos.BOTTOM_CENTER);
        inputPill.getStyleClass().add("input-pill");

        Label note = new Label(voiceNotice);
        note.setWrapText(true);
        note.setAlignment(Pos.CENTER);
        note.getStyleClass().add("footer-note");

        VBox box = new VBox(8, statusRow, inputPill, note);
        box.setMaxWidth(CONTENT_WIDTH);
        box.setAlignment(Pos.CENTER);

        StackPane footer = new StackPane(box);
        footer.getStyleClass().add("footer");
        return footer;
    }

    private void buildTypingRow() {
        HBox bubble = new HBox(typingIndicator);
        bubble.getStyleClass().addAll("bubble", "bubble-assistant", "typing-bubble");
        bubble.setAlignment(Pos.CENTER);
        typingRow.getChildren().addAll(createAvatar(), bubble);
        typingRow.setAlignment(Pos.CENTER_LEFT);
    }

    // ---------- wiring ----------

    private void bindToViewModel() {
        BooleanBinding listening = viewModel.stateProperty().isEqualTo(ChatState.LISTENING);
        BooleanBinding transcribing = viewModel.stateProperty().isEqualTo(ChatState.TRANSCRIBING);
        BooleanBinding generating = viewModel.stateProperty().isEqualTo(ChatState.GENERATING);
        BooleanBinding speaking = viewModel.stateProperty().isEqualTo(ChatState.SPEAKING);
        BooleanBinding working = transcribing.or(generating);
        busy = working.or(listening);

        // The input box and the view model's draft are the same text: typing and transcripts both land here.
        input.textProperty().bindBidirectional(viewModel.draftProperty());
        input.textProperty().addListener((obs, oldText, newText) -> input.setPrefRowCount(rowsFor(newText)));
        input.focusedProperty().addListener((obs, was, focused) -> setStyleClass(inputPill, "focused", focused));

        BooleanBinding draftBlank = Bindings.createBooleanBinding(
                () -> viewModel.draftProperty().get() == null
                        || viewModel.draftProperty().get().isBlank(),
                viewModel.draftProperty());

        statusLabel.textProperty().bind(viewModel.statusTextProperty());
        bindVisible(spinner, working);
        bindVisible(waveform, listening.or(speaking));
        bindVisible(retryButton, viewModel.retryAvailableProperty());
        bindVisible(cancelButton, busy.or(speaking));
        cancelButton.textProperty().bind(Bindings.when(speaking).then("Stop speaking").otherwise("Cancel"));
        sendButton.disableProperty().bind(busy.or(draftBlank));
        micButton.disableProperty().bind(working);
        readAloudToggle.selectedProperty().bindBidirectional(viewModel.autoSpeakProperty());

        viewModel.stateProperty().addListener((obs, oldState, newState) -> onStateChanged(newState));
        onStateChanged(viewModel.stateProperty().get());

        viewModel.messages().addListener((ListChangeListener<Message>) change -> {
            while (change.next()) {
                if (change.wasAdded() && !change.wasRemoved() && !change.wasPermutated()) {
                    change.getAddedSubList().forEach(message -> addMessageRow(message, true));
                } else {
                    redrawMessages();
                    return;
                }
            }
        });

        sendButton.setOnAction(e -> submit());
        micButton.setOnAction(e -> viewModel.toggleMic());
        cancelButton.setOnAction(e -> viewModel.cancel());
        retryButton.setOnAction(e -> viewModel.retry());
        themeButton.setOnAction(e -> applyTheme(!getStyleClass().contains(LIGHT_CLASS)));
        input.addEventFilter(KeyEvent.KEY_PRESSED, this::onInputKey);
    }

    private void onStateChanged(ChatState state) {
        boolean listening = state == ChatState.LISTENING;
        boolean speaking = state == ChatState.SPEAKING;

        statusLabel.getStyleClass().removeAll("status-failed", "status-cancelled", "status-listening", "status-speaking");
        switch (state) {
            case FAILED -> statusLabel.getStyleClass().add("status-failed");
            case CANCELLED -> statusLabel.getStyleClass().add("status-cancelled");
            case LISTENING -> statusLabel.getStyleClass().add("status-listening");
            case SPEAKING -> statusLabel.getStyleClass().add("status-speaking");
            default -> {}
        }

        waveform.getStyleClass().removeAll("wave-listening", "wave-speaking");
        waveform.getStyleClass().add(speaking ? "wave-speaking" : "wave-listening");
        waveform.setActive(listening || speaking);

        setStyleClass(micButton, "mic-active", listening);
        micIcon.getStyleClass().removeAll("icon-mic", "icon-stop");
        micIcon.getStyleClass().add(listening ? "icon-stop" : "icon-mic");
        micButton.setEffect(listening ? micGlow : null);
        if (listening) {
            micPulse.play();
        } else {
            micPulse.stop();
        }

        updateTypingIndicator(state == ChatState.GENERATING);
    }

    private void updateTypingIndicator(boolean show) {
        boolean present = messageBox.getChildren().contains(typingRow);
        if (show && !present) {
            messageBox.getChildren().add(typingRow);
            appear(typingRow);
            typingIndicator.play();
        } else if (!show && present) {
            messageBox.getChildren().remove(typingRow);
            typingIndicator.stop();
        }
    }

    private void onInputKey(KeyEvent event) {
        if (event.getCode() != KeyCode.ENTER) {
            return;
        }
        event.consume();
        if (event.isShiftDown()) {
            input.insertText(input.getCaretPosition(), "\n");
        } else {
            submit();
        }
    }

    private void submit() {
        viewModel.sendDraft();
        input.requestFocus();
    }

    // ---------- theme ----------

    private void applyTheme(boolean light) {
        setStyleClass(this, LIGHT_CLASS, light);
        // The button shows the mode you would switch to.
        themeIcon.getStyleClass().removeAll("icon-sun", "icon-moon");
        themeIcon.getStyleClass().add(light ? "icon-moon" : "icon-sun");
        try {
            preferences.put(THEME_KEY, light ? "light" : "dark");
        } catch (RuntimeException e) {
            // Remembering the theme is a nicety; ignore storage problems.
        }
    }

    private String readSavedTheme() {
        try {
            return preferences.get(THEME_KEY, "dark");
        } catch (RuntimeException e) {
            return "dark";
        }
    }

    // ---------- messages ----------

    private void redrawMessages() {
        messageBox.getChildren().clear();
        viewModel.messages().forEach(message -> addMessageRow(message, false));
        if (viewModel.stateProperty().get() == ChatState.GENERATING) {
            messageBox.getChildren().add(typingRow);
        }
    }

    private void addMessageRow(Message message, boolean animate) {
        Node row = createMessageRow(message);
        int index = messageBox.getChildren().indexOf(typingRow); // keep the "thinking" dots last
        if (index < 0) {
            index = messageBox.getChildren().size();
        }
        messageBox.getChildren().add(index, row);
        if (animate) {
            appear(row);
        }
    }

    private Node createMessageRow(Message message) {
        boolean fromUser = message.role() == Role.USER;

        Label text = new Label(message.content());
        text.setWrapText(true);
        text.setMinHeight(Region.USE_PREF_SIZE); // stops long text being cut off with "..."
        text.getStyleClass().addAll("bubble", fromUser ? "bubble-user" : "bubble-assistant");
        text.maxWidthProperty().bind(messageBox.widthProperty().multiply(0.72));
        text.setContextMenu(copyMenu(message.content()));

        Label time = new Label(TIME_FORMAT.format(message.createdAt()));
        time.getStyleClass().add("meta");
        HBox meta = new HBox(10, time);
        meta.setAlignment(fromUser ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        if (!fromUser) {
            meta.getChildren().add(createListenChip(message));
        }

        VBox column = new VBox(5, text, meta);
        column.setAlignment(fromUser ? Pos.TOP_RIGHT : Pos.TOP_LEFT);

        HBox row = fromUser ? new HBox(column) : new HBox(10, createAvatar(), column);
        row.setAlignment(fromUser ? Pos.TOP_RIGHT : Pos.TOP_LEFT);
        return row;
    }

    /** The small "Listen / Stop" button under each answer. */
    private Button createListenChip(Message message) {
        Region chipIcon = icon("icon-speaker");
        Button chip = new Button();
        chip.getStyleClass().add("chip-button");
        chip.setGraphic(chipIcon);

        BooleanBinding speakingThis = viewModel.speakingMessageIdProperty().isEqualTo(message.id());
        chip.textProperty().bind(Bindings.when(speakingThis).then("Stop").otherwise("Listen"));
        speakingThis.addListener((obs, was, now) -> swapChipIcon(chipIcon, now));
        swapChipIcon(chipIcon, speakingThis.get());

        chip.disableProperty().bind(busy);
        chip.setOnAction(e -> viewModel.toggleSpeak(message));
        return chip;
    }

    private static void swapChipIcon(Region chipIcon, boolean speaking) {
        chipIcon.getStyleClass().removeAll("icon-speaker", "icon-stop");
        chipIcon.getStyleClass().add(speaking ? "icon-stop" : "icon-speaker");
    }

    private static StackPane createAvatar() {
        Label initials = new Label("AI");
        initials.getStyleClass().add("avatar-text");
        StackPane avatar = new StackPane(initials);
        avatar.getStyleClass().add("avatar");
        avatar.setAlignment(Pos.CENTER);
        return avatar;
    }

    private static ContextMenu copyMenu(String content) {
        MenuItem copy = new MenuItem("Copy");
        copy.setOnAction(e -> {
            ClipboardContent clipboardContent = new ClipboardContent();
            clipboardContent.putString(content);
            Clipboard.getSystemClipboard().setContent(clipboardContent);
        });
        return new ContextMenu(copy);
    }

    // ---------- small helpers ----------

    private static StackPane logo(String sizeClass) {
        StackPane logo = new StackPane(icon("icon-mic"));
        logo.getStyleClass().addAll("logo", sizeClass);
        logo.setAlignment(Pos.CENTER);
        return logo;
    }

    /** A vector icon. Its shape and colour come from CSS, so it follows the theme. */
    private static Region icon(String shapeClass) {
        Region icon = new Region();
        icon.getStyleClass().addAll("icon", shapeClass);
        icon.setMouseTransparent(true);
        return icon;
    }

    private static void setStyleClass(Node node, String styleClass, boolean present) {
        node.getStyleClass().remove(styleClass);
        if (present) {
            node.getStyleClass().add(styleClass);
        }
    }

    private static void bindVisible(Node node, ObservableBooleanValue visible) {
        node.visibleProperty().bind(visible);
        node.managedProperty().bind(visible);
    }

    /** Grows the input box with its text, up to five rows. */
    private static int rowsFor(String text) {
        if (text == null || text.isEmpty()) {
            return 1;
        }
        int rows = 0;
        for (String line : text.split("\n", -1)) {
            rows += 1 + line.length() / 80;
        }
        return Math.max(1, Math.min(5, rows));
    }

    private static void appear(Node node) {
        node.setOpacity(0);
        node.setTranslateY(10);
        FadeTransition fade = new FadeTransition(Duration.millis(260), node);
        fade.setToValue(1);
        TranslateTransition slide = new TranslateTransition(Duration.millis(260), node);
        slide.setToY(0);
        slide.setInterpolator(Interpolator.EASE_OUT);
        new ParallelTransition(fade, slide).play();
    }
}
  