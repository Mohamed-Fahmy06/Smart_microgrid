/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.model;

/**
 *
 * @author hp
 */

import src.main.java.com.smartgrid.exception.InsufficientBalanceException;
import src.main.java.com.smartgrid.exception.InvalidTelemetryException;

public abstract class GridNode {
    private final String nodeId;
    private final String ownerName;
    private double walletBalance;
    private boolean online;
    protected String nodeType; // Used for polymorphic JSON serialization

    protected GridNode(String nodeId, String ownerName, double initialBalance) {
        if (initialBalance < 0) {
            throw new InvalidTelemetryException("Initial wallet balance cannot be negative.");
        }
        this.nodeId = nodeId;
        this.ownerName = ownerName;
        this.walletBalance = initialBalance;
        this.online = true;
    }

    public abstract double calculateNetEnergyKw();
    public abstract void reactToGridStress(double frequencyHz);

    public void debitWallet(double amount) throws InsufficientBalanceException {
        if (amount > walletBalance) {
            throw new InsufficientBalanceException(
                String.format("Node %s has $%.2f, needs $%.2f", nodeId, walletBalance, amount));
        }
        this.walletBalance -= amount;
    }

    public void creditWallet(double amount) {
        if (amount > 0) {
            this.walletBalance += amount;
        }
    }

    public String getNodeId() { return nodeId; }
    public String getOwnerName() { return ownerName; }
    public double getWalletBalance() { return walletBalance; }
    public boolean isOnline() { return online; }
    public void setOnline(boolean online) { this.online = online; }
}
