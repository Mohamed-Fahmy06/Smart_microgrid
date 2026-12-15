/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.model;

/**
 *
 * @author hp
 */

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class NeighborhoodSubstation {
    private final String substationId;
    private final double maxCapacityKw;
    private final List<GridNode> connectedNodes = new ArrayList<>();

    public NeighborhoodSubstation(String substationId, double maxCapacityKw) {
        this.substationId = substationId;
        this.maxCapacityKw = maxCapacityKw;
    }

    public void registerNode(GridNode node) {
        if (node != null && !connectedNodes.contains(node)) {
            connectedNodes.add(node);
        }
    }

    public boolean removeNode(String nodeId) {
        return connectedNodes.removeIf(n -> n.getNodeId().equals(nodeId));
    }

    public List<GridNode> getConnectedNodes() {
        return Collections.unmodifiableList(connectedNodes);
    }

    public double getTotalSupplyKw() {
        return connectedNodes.stream()
                .filter(GridNode::isOnline)
                .mapToDouble(GridNode::calculateNetEnergyKw)
                .filter(net -> net > 0)
                .sum();
    }

    public double getTotalDemandKw() {
        return connectedNodes.stream()
                .filter(GridNode::isOnline)
                .mapToDouble(GridNode::calculateNetEnergyKw)
                .filter(net -> net < 0)
                .map(Math::abs)
                .sum();
    }

    public String getSubstationId() { return substationId; }
    public double getMaxCapacityKw() { return maxCapacityKw; }
    
    public void clearNodes() { connectedNodes.clear(); }
}