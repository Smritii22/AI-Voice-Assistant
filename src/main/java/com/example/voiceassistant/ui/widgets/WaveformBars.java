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
import javafx.scene.layout.Region;
import javafx.util.Duration;

/**
 * A small row of bars that bounce like an audio equalizer. Purely decorative: it signals
 * that the assistant is listening or speaking, it does not measure sound.
 */
public final class WaveformBars extends HBox {

    private static final double[] PEAKS = {0.55, 0.95, 0.65, 1.0, 0.75, 0.9, 0.6};
    private static final int[] MILLIS = {380, 300, 430, 340, 400, 310, 360};
    private static final double REST = 0.25;

    private final List<Region> bars = new ArrayList<>();
    private final List<Timeline> timelines = new ArrayList<>();

    public WaveformBars() {
        super(3);
        setAlignment(Pos.CENTER);
        getStyleClass().add("waveform");
        setMinHeight(22);
        setPrefHeight(22);
        setMaxHeight(22);

        for (int i = 0; i < PEAKS.length; i++) {
            Region bar = new Region();
            bar.getStyleClass().add("wave-bar");
            bar.setMinSize(3, 20);
            bar.setPrefSize(3, 20);
            bar.setMaxSize(3, 20);
            bar.setScaleY(REST);
            bars.add(bar);
            getChildren().add(bar);

            Timeline timeline = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(bar.scaleYProperty(), REST, Interpolator.EASE_BOTH)),
                    new KeyFrame(
                            Duration.millis(MILLIS[i]),
                            new KeyValue(bar.scaleYProperty(), PEAKS[i], Interpolator.EASE_BOTH)));
            timeline.setAutoReverse(true);
            timeline.setCycleCount(Animation.INDEFINITE);
            timelines.add(timeline);
        }
    }

    /** Starts or stops the animation. Stopped bars rest at a low height. */
    public void setActive(boolean active) {
        for (int i = 0; i < timelines.size(); i++) {
            if (active) {
                timelines.get(i).play();
            } else {
                timelines.get(i).stop();
                bars.get(i).setScaleY(REST);
            }
        }
    }
}
 