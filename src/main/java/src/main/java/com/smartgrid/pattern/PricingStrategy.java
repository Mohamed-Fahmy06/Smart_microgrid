/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.pattern;

/**
 *
 * @author hp
 */

public interface PricingStrategy {
    String getName();
    double calculateMarketPrice(double totalSupplyKw, double totalDemandKw);
}
