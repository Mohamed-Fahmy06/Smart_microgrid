/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.pattern;

/**
 *
 * @author hp
 */
public class GreenSubsidyStrategy implements PricingStrategy {
    private static final double BASE_RATE = 0.15;

    @Override
    public String getName() { return "Green Solar Surplus Subsidy"; }

    @Override
    public double calculateMarketPrice(double totalSupplyKw, double totalDemandKw) {
        if (totalSupplyKw > totalDemandKw) {
            return 0.09; // Discounted green surplus rate
        }
        return BASE_RATE;
    }
}