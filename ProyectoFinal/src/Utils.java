import java.awt.Color;

/**
 * Utilidades pequeñas.
 */
public class Utils {
    private static final Color[] COLORS = {
        new Color(0x1f77b4), new Color(0xff7f0e), new Color(0x2ca02c),
        new Color(0xd62728), new Color(0x9467bd), new Color(0x8c564b),
        new Color(0xe377c2), new Color(0x7f7f7f), new Color(0xbcbd22),
        new Color(0x17becf)
    };

    public static Color pickColor(int id) {
        return COLORS[(id - 1) % COLORS.length];
    }

    public static String formatTimeTicks(int ticks) {
        return ticks + " t";
    }

    public static String colorToHex(Color c) {
        if (c == null) return "#000000";
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }
}