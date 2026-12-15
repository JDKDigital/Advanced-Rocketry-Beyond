package advRocketry.orbit;

import com.mojang.serialization.Codec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.List;

public final class HorizonModules {
    public static final int DEFAULT_BONUS = 25;
    public static final HorizonModules NONE = new HorizonModules(List.of());
    private static final Codec<List<Integer>> BONUSES = Codec.intRange(1, 60000).listOf(0, 6);
    private static final Codec<HorizonModules> LEGACY = Codec.withAlternative(
            BONUSES.xmap(
                    values -> new HorizonModules(values.stream()
                            .map(value -> value == 15 ? DEFAULT_BONUS : value)
                            .toList()),
                    HorizonModules::bonuses),
            Codec.intRange(0, 60000),
            HorizonModules::fromLegacy);
    // A named field distinguishes new datapack-defined 15% modules from old stock modules.
    public static final Codec<HorizonModules> CODEC = Codec.withAlternative(
            BONUSES.fieldOf("bonuses").codec().xmap(HorizonModules::new, HorizonModules::bonuses), LEGACY);
    private static final BigDecimal MAX_FE = BigDecimal.valueOf(Integer.MAX_VALUE);

    private final List<Integer> bonuses;
    private final BigDecimal factor;

    public HorizonModules(List<Integer> bonuses) {
        this.bonuses = List.copyOf(bonuses);
        BigDecimal product = BigDecimal.ONE;
        for (int percent : bonuses) product = product.multiply(BigDecimal.valueOf(100L + percent, 2));
        factor = product;
    }

    public List<Integer> bonuses() {
        return bonuses;
    }

    // Older saves stored only the sum. Recover stock module counts and preserve other totals as one bonus.
    static HorizonModules fromLegacy(int total) {
        if (total == 0) return NONE;
        if (total <= 90 && total % 15 == 0) return new HorizonModules(Collections.nCopies(total / 15, DEFAULT_BONUS));
        return new HorizonModules(List.of(total));
    }

    public boolean active() {
        return !bonuses.isEmpty();
    }

    public int output(int base) {
        return factor.multiply(BigDecimal.valueOf(base)).min(MAX_FE).intValue();
    }

    public float bonusPercent() {
        return factor.subtract(BigDecimal.ONE).movePointRight(2).floatValue();
    }

    public static String displayPercent(float bonus) {
        return new BigDecimal(Float.toString(bonus))
                .setScale(1, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof HorizonModules modules && bonuses.equals(modules.bonuses);
    }

    @Override
    public int hashCode() {
        return bonuses.hashCode();
    }
}
