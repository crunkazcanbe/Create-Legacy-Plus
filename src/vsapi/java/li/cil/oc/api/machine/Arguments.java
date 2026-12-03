package li.cil.oc.api.machine;

/** OpenComputers 1.8.9 API signature stub (compile only, never packed): the subset Create: Aerodyne calls. */
public interface Arguments extends Iterable<Object> {
    int count();
    boolean checkBoolean(int index);
    double checkDouble(int index);
    boolean optBoolean(int index, boolean def);
    double optDouble(int index, double def);
    boolean isDouble(int index);
}
