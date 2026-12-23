package com.example.data.engine

import kotlin.math.max
import kotlin.math.min

data class PhoneticMatchResult(
    val similarity: Float,
    val expectedChar: Char? = null,
    val heardChar: Char? = null,
    val makhrajTipTr: String? = null
)

/**
 * Arabic Makharij (articulation point) phonetic similarity scorer.
 * Distinguishes unrelated wrong words from subtle articulation/emphatic swaps
 * (e.g., ص/س, ط/ت, ض/د, ق/ك, ح/ه, ع/أ, غ/خ, ز/ذ/ظ).
 */
object ArabicPhoneticMatcher {

    private data class MakhrajPairRule(
        val a: Char,
        val b: Char,
        val cost: Float,
        val tipTr: String
    )

    private val PAIR_RULES = listOf(
        MakhrajPairRule('ط', 'ت', 0.30f, "Kalın 'ط' (tı) ile ince 'ت' (te) harfini ayırt edin; 'ط' harfinde dil kökünü yukarı kaldırıp kalınlaştırın."),
        MakhrajPairRule('ص', 'س', 0.30f, "Kalın 'ص' (sad) ile ince 'س' (sin) harfini ayırt edin; 'ص' harfini dolgun ve kalın okuyun."),
        MakhrajPairRule('ض', 'د', 0.32f, "Kalın 'ض' (dad) ile ince 'د' (dal) çıkışını kontrol edin; 'ض' dil yanını üst azı dişlerine yaslayarak çıkar."),
        MakhrajPairRule('ض', 'ص', 0.34f, "'ض' (dad) harfini ıslıklı 'ص' (sad) yerine dil yanını üst azı dişlerine yaslayarak kalın çıkarın."),
        MakhrajPairRule('ظ', 'ذ', 0.32f, "Peltek kalın 'ظ' (zı) ile peltek ince 'ذ' (zel) harfini ayırın; dil ucu üst ön dişlere değsin."),
        MakhrajPairRule('ظ', 'ز', 0.36f, "'ظ' peltek ve kalındır; keskin 'ز' (ze) sesiyle karıştırmadan dil ucunu dişlere dokundurun."),
        MakhrajPairRule('ذ', 'ز', 0.36f, "'ذ' (zel) peltek harftir; dil ucunu üst ön dişlerin ucuna dokundurarak okuyun."),
        MakhrajPairRule('ث', 'س', 0.35f, "'ث' (se) peltek harftir; keskin 'س' (sin) yerine dil ucunu ön dişlere hafifçe değdirin."),
        MakhrajPairRule('ق', 'ك', 0.32f, "Kalın 'ق' (kaf) dil kökünden boğaza yakın çıkar; ince 'ك' (kef) ile karıştırmayın."),
        MakhrajPairRule('ح', 'ه', 0.34f, "'ح' (ha) orta boğazdan nefes sürtünmesiyle keskin çıkar; yumuşak 'ه' (he) harfinden ayırın."),
        MakhrajPairRule('ع', 'ا', 0.36f, "'ع' (ayn) orta boğazdan gelen belirgin bir sestir; düz elif/hemze gibi geçmeyin."),
        MakhrajPairRule('غ', 'خ', 0.38f, "'غ' (ğayn) ve 'خ' (hı) boğaz üstünden çıkar; titreme ve nefes farkına dikkat edin."),
        MakhrajPairRule('ر', 'ل', 0.42f, "'ر' (ra) ve 'ل' (lam) mahreçleri yakındır; harfi net ve doğru noktadan çıkarın.")
    )

    private val ruleLookup: Map<Pair<Char, Char>, MakhrajPairRule> by lazy {
        buildMap {
            for (r in PAIR_RULES) {
                put(r.a to r.b, r)
                put(r.b to r.a, r)
            }
        }
    }

    /**
     * Computes weighted phonetic similarity between two Arabic words using normalized skeletons
     * and the makharij confusion matrix. Returns the dominant substituted letter pair and a
     * concise Turkish articulation tip when a close makhraj swap is detected.
     */
    fun match(expectedRaw: String, spokenRaw: String): PhoneticMatchResult {
        val a = ArabicQuranNormalizer.normalize(expectedRaw)
        val b = ArabicQuranNormalizer.normalize(spokenRaw)
        if (a.isEmpty() || b.isEmpty()) return PhoneticMatchResult(0f)
        if (a == b) return PhoneticMatchResult(1f)

        val maxLen = max(a.length, b.length)
        val dp = Array(a.length + 1) { FloatArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i.toFloat()
        for (j in 0..b.length) dp[0][j] = j.toFloat()

        var bestSwapRule: MakhrajPairRule? = null
        var bestExpChar: Char? = null
        var bestSpkChar: Char? = null

        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val ca = a[i - 1]
                val cb = b[j - 1]
                val subCost = when {
                    ca == cb -> 0f
                    else -> {
                        val rule = ruleLookup[ca to cb]
                        if (rule != null) {
                            rule.cost
                        } else 1f
                    }
                }
                val del = dp[i - 1][j] + 1f
                val ins = dp[i][j - 1] + 1f
                val sub = dp[i - 1][j - 1] + subCost
                dp[i][j] = min(sub, min(del, ins))
            }
        }

        // Backtrack to find the first makhraj substitution pair if present
        var bi = a.length
        var bj = b.length
        while (bi > 0 && bj > 0) {
            val ca = a[bi - 1]
            val cb = b[bj - 1]
            val rule = if (ca != cb) ruleLookup[ca to cb] else null
            val subCost = when {
                ca == cb -> 0f
                rule != null -> rule.cost
                else -> 1f
            }
            if (dp[bi][bj] == dp[bi - 1][bj - 1] + subCost) {
                if (rule != null && bestSwapRule == null) {
                    bestSwapRule = rule
                    bestExpChar = ca
                    bestSpkChar = cb
                }
                bi--
                bj--
            } else if (dp[bi][bj] == dp[bi - 1][bj] + 1f) {
                bi--
            } else {
                bj--
            }
        }

        val sim = (1f - (dp[a.length][b.length] / maxLen.toFloat())).coerceIn(0f, 1f)
        return PhoneticMatchResult(
            similarity = sim,
            expectedChar = bestExpChar,
            heardChar = bestSpkChar,
            makhrajTipTr = bestSwapRule?.tipTr
        )
    }
}
