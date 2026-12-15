/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.pattern;

/**
 *
 * @author hp
 */
public class FlatTariffStrategy implements PricingStrategy {
    private static final double BASE_RATE = 0.15;

    @Override
    public String getName() { return "Flat Tariff ($0.15/kWh)"; }

    @Override
    public double calculateMarketPrice(double totalSupplyKw, double totalDemandKw) {
        return BASE_RATE;
    }
}
