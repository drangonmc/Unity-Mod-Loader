package net.fabricmc.loader.impl;
import net.fabricmc.loader.api.ObjectShare;
public final class UnityObjectShare {
    public static ObjectShare create(){return new ObjectShareImpl();}
}
