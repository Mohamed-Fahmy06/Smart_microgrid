
package src.main.java.com.smartgrid.pattern;


public interface GridObserver {
    
    void onGridStressUpdate(double currentFrequencyHz, GridStatus status);
    
}
