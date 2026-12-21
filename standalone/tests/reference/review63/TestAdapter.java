package qa.review63;

public final class TestAdapter implements net.fabricmc.loader.api.LanguageAdapter {
    public <T>T create(net.fabricmc.loader.api.ModContainer mod,String name,Class<T> type) throws net.fabricmc.loader.api.LanguageAdapterException {
        return net.fabricmc.loader.api.LanguageAdapter.getDefault().create(mod,name,type);
    }
}
