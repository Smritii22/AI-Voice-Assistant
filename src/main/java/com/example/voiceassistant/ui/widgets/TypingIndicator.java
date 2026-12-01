package com.example.voiceassistant.ui.widgets;

import java.util.ArrayList;
import java.util.List;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.layout.HBox;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/** Three bouncing dots shown while the assistant is working on an answer. */
public final class TypingIndicator extends HBox {

    private final List<Circle> dots = new ArrayList<>();
    private final List<Timeline> timelines = new ArrayList<>();

    public TypingIndicator() {
        super(6);
        setAlignment(Pos.CENTER);
        getStyleClass().add("typing-indicator");

        for (int i = 0; i < 3; i++) {
            Circle dot = new Circle(3.5);
            dot.getStyleClass().add("typing-dot");
            dot.setOpacity(0.4);
            dots.add(dot);
            getChildren().add(dot);

            Timeline timeline = new Timeline(
                    new KeyFrame(
                            Duration.ZERO,
                            new KeyValue(dot.translateYProperty(), 0, Interpolator.EASE_BOTH),
                            new KeyValue(dot.opacityProperty(), 0.4, Interpolator.EASE_BOTH)),
                    new KeyFrame(
                            Duration.millis(280),
                            new KeyValue(dot.translateYProperty(), -5, Interpolator.EASE_BOTH),
                            new KeyValue(dot.opacityProperty(), 1.0, Interpolator.EASE_BOTH)),
                    new KeyFrame(
                            Duration.millis(560),
                            new KeyValue(dot.translateYProperty(), 0, Interpolator.EASE_BOTH),
                            new KeyValue(dot.opacityProperty(), 0.4, Interpolator.EASE_BOTH)),
                    new KeyFrame(Duration.millis(900)));
            timeline.setDelay(Duration.millis(i * 150L));
            timeline.setCycleCount(Animation.INDEFINITE);
            timelines.add(timeline);
        }
    }

    public void play() {
        timelines.forEach(Timeline::play);
    }

    public void stop() {
        for (int i = 0; i < timelines.size(); i++) {
            timelines.get(i).stop();
            dots.get(i).setTranslateY(0);
            dots.get(i).setOpacity(0.4);
        }
    }
} 