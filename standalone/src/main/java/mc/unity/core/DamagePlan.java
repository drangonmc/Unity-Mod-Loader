package mc.unity.core;

/** Per-hit modifier decisions. Offsets preserve later platform reductions on the same hit. */
public record DamagePlan(float remembered,float cooldown,float early,float shield,float armorOffset,float magicOffset,float absorptionOffset) {}
