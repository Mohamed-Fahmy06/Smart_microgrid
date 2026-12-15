/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.util;

/**
 *
 * @author hp
 */

public class SimulationClock {
    private int currentHour = 8; // Starts at 8:00 AM
    private int dayCount = 1;

    public void advanceHour() {
        currentHour++;
        if (currentHour >= 24) {
            currentHour = 0;
            dayCount++;
        }
    }

    public double getCurrentSolarIrradiance() {
        if (currentHour < 6 || currentHour > 19) {
            return 0.0; // Nighttime
        }
        // Bell curve peaking at 13:00 (1:00 PM)
        double distanceFromPeak = Math.abs(13 - currentHour);
        return Math.max(0.1, Math.round((1.0 - (distanceFromPeak / 8.0)) * 100.0) / 100.0);
    }

    public String getFormattedTime() {
        return String.format("Day %d - %02d:00", dayCount, currentHour);
    }

    public int getCurrentHour() { return currentHour; }
}
