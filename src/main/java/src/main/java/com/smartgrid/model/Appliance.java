/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.model;

/**
 *
 * @author hp
 */

import src.main.java.com.smartgrid.exception.InvalidTelemetryException;

public class Appliance implements Sheddable {
    private final String name;
    private final double powerRatingKw;
    private boolean active;
    private final boolean essential;

    public Appliance(String name, double powerRatingKw, boolean essential) {
        if (powerRatingKw < 0) {
            throw new InvalidTelemetryException("Appliance power rating cannot be negative.");
        }
        this.name = name;
        this.powerRatingKw = powerRatingKw;
        this.essential = essential;
        this.active = true;
    }

    @Override
    public boolean isEssential() { return essential; }

    @Override
    public double shedLoad() {
        if (!essential && active) {
            active = false;
            return powerRatingKw;
        }
        return 0.0;
    }

    @Override
    public void restoreLoad() {
        this.active = true;
    }

    public String getName() { return name; }
    public double getPowerRatingKw() { return active ? powerRatingKw : 0.0; }
    public double getRatedPowerKw() { return powerRatingKw; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}