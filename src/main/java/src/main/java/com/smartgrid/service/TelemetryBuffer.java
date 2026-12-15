/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.service;

/**
 *
 * @author hp
 */
import src.main.java.com.smartgrid.model.GridNode;
import java.util.*;

public class TelemetryBuffer<T extends GridNode> {
    private final Map<String, Deque<Double>> historyMap = new HashMap<>();
    private final int maxWindowSize;

    public TelemetryBuffer(int maxWindowSize) {
        this.maxWindowSize = maxWindowSize;
    }

    public void recordReading(T node, double netKw) {
        historyMap.putIfAbsent(node.getNodeId(), new ArrayDeque<>());
        Deque<Double> window = historyMap.get(node.getNodeId());
        if (window.size() >= maxWindowSize) {
            window.removeFirst();
        }
        window.addLast(netKw);
    }

    public double getRollingAverage(String nodeId) {
        Deque<Double> window = historyMap.get(nodeId);
        if (window == null || window.isEmpty()) return 0.0;
        double sum = 0.0;
        for (double val : window) sum += val;
        return Math.round((sum / window.size()) * 100.0) / 100.0;
    }
}
