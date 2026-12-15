
package src.main.java.com.smartgrid.pattern;

import java.util.ArrayList;
import java.util.List;

public class SubstationMonitor implements GridSubject {
    private double currentFrequencyHz = 50.0;
    private GridStatus status = GridStatus.NORMAL;
    private final List<GridObserver> observers = new ArrayList<>();

    @Override
    public void registerObserver(GridObserver observer) {
        if (observer != null && !observers.contains(observer)) {
            observers.add(observer);
        }
    }

    @Override
    public void removeObserver(GridObserver observer) {
        observers.remove(observer);
    }

    @Override
    public void notifyObservers() {
        for (GridObserver observer : observers) {
            observer.onGridStressUpdate(currentFrequencyHz, status);
        }
    }

    public void evaluateGridHealth(double totalSupplyKw, double totalDemandKw) {
        double netImbalance = totalSupplyKw - totalDemandKw;
        this.currentFrequencyHz = Math.max(47.5, Math.min(51.5, 50.0 + (netImbalance * 0.02)));

        if (currentFrequencyHz < 49.2) {
            this.status = GridStatus.CRITICAL_STRESS;
        } else if (currentFrequencyHz < 49.7) {
            this.status = GridStatus.WARNING;
        } else {
            this.status = GridStatus.NORMAL;
        }
        notifyObservers();
    }

    public double getCurrentFrequencyHz() { return currentFrequencyHz; }
    public GridStatus getStatus() { return status; }
}
