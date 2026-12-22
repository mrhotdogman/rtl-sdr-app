package se.rakel.monitor

import java.util.Locale

/**
 * Frekvensband per land. Alla band mäts i kanaler (25 kHz för TETRA).
 * Källor: ECC/DEC/(08)05 och ITU-R Res. 646 (380-385/390-395 MHz för blåljus),
 * RTR (Österrike), nationella frekvensplaner (Sverige: PTS, Nederländerna: 380-386,5/390-396,5).
 * Banden är typiska/harmoniserade tilldelningar – nationella planer kan avvika,
 * därför finns även "eget område".
 */
data class Band(
    val id: String,
    val labelKey: String,          // I18n-nyckel: band_uplink / band_downlink / band_civil
    val startMHz: Double,
    val stopMHz: Double,
    val channelKHz: Double = 25.0,
)

data class Region(
    val id: String,
    val iso: String?,              // ISO 3166-1 alfa-2 för landnamn på valt språk, annars null
    val fallbackName: String,      // används om landnamn saknas
    val nameKey: String?,          // I18n-nyckel för generiska poster
    val system: String,            // t.ex. "RAKEL"
    val bands: List<Band>,
) {
    fun displayName(lang: String): String {
        if (nameKey != null) return I18n.t(lang, nameKey)
        if (iso != null) {
            val n = Locale("", iso).getDisplayCountry(Locale.forLanguageTag(lang))
            if (n.isNotBlank() && n != iso) return n.replaceFirstChar { it.uppercase() }
        }
        return fallbackName
    }
}

object Regions {
    const val CUSTOM_ID = "CUSTOM"

    private fun pair(upStart: Double = 380.0, upStop: Double = 385.0, downStart: Double = 390.0, downStop: Double = 395.0) =
        listOf(
            Band("up", "band_uplink", upStart, upStop),
            Band("down", "band_downlink", downStart, downStop),
        )

    val all: List<Region> = listOf(
        Region("SE", "SE", "Sweden", null, "RAKEL", pair()),
        Region("NO", "NO", "Norway", null, "Nødnett", pair()),
        Region("DK", "DK", "Denmark", null, "SINE", pair()),
        Region("FI", "FI", "Finland", null, "VIRVE", pair()),
        Region("DE", "DE", "Germany", null, "BOS Digitalfunk", pair()),
        Region(
            "AT", "AT", "Austria", null, "Digitalfunk BOS Austria",
            // 385–390 / 395–399,9 MHz: civil digital trunking enligt RTR.
            pair() + listOf(
                Band("civil_up", "band_civil", 385.0, 390.0),
                Band("civil_down", "band_civil", 395.0, 399.9),
            ),
        ),
        // Nederländerna: 380–386,5 / 390–396,5 MHz enligt europeisk bandlista.
        Region("NL", "NL", "Netherlands", null, "C2000", pair(380.0, 386.5, 390.0, 396.5)),
        Region("BE", "BE", "Belgium", null, "ASTRID", pair()),
        Region("GB", "GB", "United Kingdom", null, "Airwave", pair()),
        Region("IE", "IE", "Ireland", null, "TETRA (NDRS)", pair()),
        Region("EU", null, "Europe (generic)", "region_eu", "TETRA", pair()),
        Region(
            "EU410", null, "Europe civil TETRA", "region_civil410", "TETRA / PAMR",
            listOf(Band("civil", "band_civil", 410.0, 430.0)),
        ),
    )

    fun find(id: String): Region? = all.firstOrNull { it.id == id }
}
