package com.tonghui.canvas;

import org.jhotdraw.draw.Figure;
import java.io.Serializable;
import java.util.*;

final class PageLayers implements Serializable {
    private static final long serialVersionUID = 1L;
    final List<String> order = new ArrayList<>(List.of("1"));
    String active = "1";
    private final Map<Figure, String> owners = new IdentityHashMap<>();

    PageLayers snapshot(List<Figure> live) {
        PageLayers copy = new PageLayers();
        copy.order.clear();
        copy.order.addAll(order);
        copy.active = active;
        for (Figure figure : live) copy.owners.put(figure, owner(figure));
        return copy;
    }

    String owner(Figure figure) {
        return owners.getOrDefault(figure, "1");
    }

    void assign(Figure figure) {
        owners.putIfAbsent(figure, active);
    }

    void receive(Figure figure, String id) {
        if (!order.contains(id)) order.add(0, id);
        owners.put(figure, id);
    }

    void merge(List<String> incoming) {
        List<String> merged = new ArrayList<>(new LinkedHashSet<>(incoming));
        for (String id : order) if (!merged.contains(id)) merged.add(id);
        order.clear();
        order.addAll(merged);
    }

    // Stable sort preserves the stacking order of objects within each layer.
    void sort(List<Figure> figures) {
        if (order.size() < 2) return;
        Map<String, Integer> ranks = new HashMap<>();
        for (int i = 0; i < order.size(); i++) ranks.put(order.get(i), i);
        figures.sort(Comparator.comparingInt(f -> ranks.get(owner(f))));
    }
}
