package com.xshonsi.cobbleroyale.mc.block.grand;

import net.minecraft.world.level.block.state.properties.Property;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Custom Minecraft BlockState property named {@code part} whose allowed values are the exact
 * {@code p_x_y_z} parts declared in an assembly's Codex manifest.
 *
 * <p>Minecraft's {@code StateDefinition.Builder.validateProperty()} strictly requires every block
 * property to declare at least two possible values. For single-block assemblies (such as the 1x1x1
 * {@code royale_table_perch}), an inert sentinel value ({@code unused}) is appended so the
 * {@code part=p_0_0_0} property remains 100% compatible with blockstates, loot tables, and all 13
 * NBT structures without ever being placed in the world.
 */
public final class GrandPartProperty extends Property<GrandPart> {
    private static final GrandPart SINGLETON_SENTINEL = new GrandPart("unused", 1, 0, 0);

    private final List<GrandPart> values;
    private final Map<String, GrandPart> byName;

    public GrandPartProperty(List<GrandPart> parts) {
        super("part", GrandPart.class);
        if (parts == null || parts.isEmpty()) {
            throw new IllegalArgumentException("GrandPartProperty requires at least one part");
        }
        List<GrandPart> effective = parts.size() == 1
                ? List.of(parts.getFirst(), SINGLETON_SENTINEL)
                : List.copyOf(parts);
        this.values = effective;
        Map<String, GrandPart> lookup = new LinkedHashMap<>(effective.size());
        for (GrandPart part : this.values) {
            if (lookup.put(part.name(), part) != null) {
                throw new IllegalArgumentException("Duplicate GrandPart: " + part.name());
            }
        }
        this.byName = Collections.unmodifiableMap(lookup);
    }

    @Override
    public Collection<GrandPart> getPossibleValues() {
        return values;
    }

    @Override
    public String getName(GrandPart value) {
        return value.name();
    }

    @Override
    public Optional<GrandPart> getValue(String value) {
        return Optional.ofNullable(byName.get(value));
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof GrandPartProperty that) || !super.equals(other)) {
            return false;
        }
        return values.equals(that.values);
    }

    @Override
    public int generateHashCode() {
        return 31 * super.generateHashCode() + values.hashCode();
    }
}
