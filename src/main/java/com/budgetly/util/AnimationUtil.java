package com.budgetly.util;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.Timeline;
import javafx.animation.Transition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.util.Duration;

import java.util.List;

/** Reusable animations, so views never hand-write Timelines. */
public final class AnimationUtil {

    private AnimationUtil() { }

    public static Animation fadeIn(Node node, int ms) {
        node.setOpacity(0);
        FadeTransition f = new FadeTransition(Duration.millis(ms), node);
        f.setToValue(1);
        f.play();
        return f;
    }

    /** Fades in while sliding up from {@code fromY} pixels below its final position. */
    public static Animation slideFadeIn(Node node, double fromY, int ms, int delayMs) {
        node.setOpacity(0);
        node.setTranslateY(fromY);
        FadeTransition fade = new FadeTransition(Duration.millis(ms), node);
        fade.setToValue(1);
        TranslateTransition slide = new TranslateTransition(Duration.millis(ms), node);
        slide.setToY(0);
        slide.setInterpolator(Interpolator.EASE_OUT);
        ParallelTransition both = new ParallelTransition(fade, slide);
        both.setDelay(Duration.millis(delayMs));
        both.play();
        return both;
    }

    /** Each node appears slightly after the previous one. */
    public static void staggerIn(List<? extends Node> nodes) {
        for (int i = 0; i < nodes.size(); i++) {
            slideFadeIn(nodes.get(i), 14, 320, i * 70);
        }
    }

    /** Card rises 3px on hover and settles back on exit. */
    public static void hoverLift(Node node) {
        TranslateTransition up = new TranslateTransition(Duration.millis(140), node);
        up.setToY(-3);
        TranslateTransition down = new TranslateTransition(Duration.millis(160), node);
        down.setToY(0);
        node.setOnMouseEntered(e -> { down.stop(); up.playFromStart(); });
        node.setOnMouseExited(e -> { up.stop(); down.playFromStart(); });
    }

    /** Counts a money label from one value to another, e.g. ₹0.00 -> ₹12,450.00. */
    public static Animation countUp(Label label, long fromMinor, long toMinor, int ms) {
        Transition t = new Transition() {
            {
                setCycleDuration(Duration.millis(ms));
                setInterpolator(Interpolator.EASE_OUT);
            }

            @Override
            protected void interpolate(double frac) {
                label.setText(Money.format(Math.round(fromMinor + (toMinor - fromMinor) * frac)));
            }
        };
        t.setOnFinished(e -> label.setText(Money.format(toMinor)));
        t.play();
        return t;
    }

    /** Smoothly fills a progress bar (used by budget bars in Phase 4). */
    public static Animation animateProgress(ProgressBar bar, double target, int ms) {
        Timeline tl = new Timeline(new KeyFrame(Duration.millis(ms),
                new KeyValue(bar.progressProperty(), target, Interpolator.EASE_BOTH)));
        tl.play();
        return tl;
    }
}
