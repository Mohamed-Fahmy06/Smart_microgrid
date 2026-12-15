
package src.main.java.com.smartgrid.pattern;


public interface GridSubject {
    
    void registerObserver(GridObserver o);
    
    void removeObserver(GridObserver o);
    
    void notifyObservers();
    
}
