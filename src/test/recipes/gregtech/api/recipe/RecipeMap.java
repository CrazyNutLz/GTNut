package gregtech.api.recipe;
public final class RecipeMap<T extends RecipeMapBackend> {
    public final T type;
    public int amps = 1;
    public RecipeMap(T value) { type = value; }
    public T getBackend() { return type; }
    public int getAmperage() { return amps; }
}
