package interview.learn_from_heart;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;

/**
 * 写法 D：PropertyChangeSupport——同步、进程内观察者。
 * PropertyObserverDemo
 */
public class PropertyObserverDemo {
    public static void main(String[] args) {
        PropertyChangeSupport changes = new PropertyChangeSupport(new Object());
        PropertyChangeListener listener = event -> System.out.println(event.getOldValue() + "->" + event.getNewValue());
        changes.addPropertyChangeListener("status", listener);
        try {
            changes.firePropertyChange("status", "NEW", "PAID");
        } finally {
            changes.removePropertyChangeListener("status", listener);
        }
    }
}
