package com.budgetly.ui;

import com.budgetly.util.AnimationUtil;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Swaps the content area with a cross-fade. Views are created lazily, once, then reused. */
public final class ViewRouter {

    private final StackPane host = new StackPane();
    private final Map<String, Supplier<Node>> factories = new HashMap<>();
    private final Map<String, Node> cache = new HashMap<>();
    private Node current;
    private Animation running;

    public StackPane host() {
        return host;
    }

    public void register(String id, Supplier<Node> factory) {
        factories.put(id, factory);
    }

    public void show(String id) {
        Node next = cache.computeIfAbsent(id, k -> factories.get(k).get());

        if (running != null) {
            running.stop();
            host.getChildren().forEach(n -> n.setOpacity(1));
        }
        if (next == current) return;

        if (current == null || !host.getChildren().contains(current)) {
            swap(next);
            return;
        }
        FadeTransition out = new FadeTransition(Duration.millis(110), current);
        out.setToValue(0);
        out.setOnFinished(e -> swap(next));
        running = out;
        out.play();
    }

    private void swap(Node next) {
        host.getChildren().forEach(n -> n.setOpacity(1));
        host.getChildren().setAll(next);
        current = next;
        running = AnimationUtil.slideFadeIn(next, 10, 200, 0);
    }
}
