/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Interface.java to edit this template
 */
package src.main.java.com.smartgrid.model;

/**
 *
 * @author hp
 */
public interface EnergyTradable {
    EnergyOrder createOrder(double currentMarketPrice);
    void settleTransaction(double kwh, double totalCost, boolean isBuyer);
}
