/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.pattern;

/**
 *
 * @author hp
 */
public class PeakSurgePricingStrategy implements PricingStrategy {
    private static final double BASE_RATE = 0.15;

    @Override
    public String getName() { return "Peak Surge Dynamic Pricing"; }

    @Override
    public double calculateMarketPrice(double totalSupplyKw, double totalDemandKw) {
        if (totalSupplyKw <= 0) return BASE_RATE * 2.5;
        double ratio = totalDemandKw / totalSupplyKw;
        double multiplier = Math.max(1.0, Math.min(2.5, ratio));
        return Math.round(BASE_RATE * multiplier * 100.0) / 100.0;
    }
}
