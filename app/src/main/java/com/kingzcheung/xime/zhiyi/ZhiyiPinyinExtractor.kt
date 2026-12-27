package com.kingzcheung.xime.zhiyi

import com.kingzcheung.xime.settings.DoublePinyinScheme
import java.util.concurrent.ConcurrentHashMap

/**
 * 从 Wright 的 Rime 组合态（[preeditText]、[inputText]、首选读音注释与双拼方案）提取
 * 供知意 Laya 模型使用的标准拼音音节单元 `List<Pair<kind, syllable>>`。
 *
 * - `kind = "f"`：完整拼音音节（如 `"gong"`, `"yuan"`）
 * - `kind = "p"`：简拼/不完整音节前缀（如 `"w"`, `"m"`, `"zh"`）
 *
 * 兼容 26 键全拼、自然码双拼、自然码 18 键、九键拼音。
 */
internal object ZhiyiPinyinExtractor {

    /** 汉语拼音合法音节表（不含声调，ü 归一化为 v）。 */
    private val VALID_SYLLABLES: Set<String> = hashSetOf(
        "a", "ai", "an", "ang", "ao",
        "ba", "bai", "ban", "bang", "bao", "bei", "ben", "beng", "bi", "bian", "biao", "bie", "bin", "bing", "bo", "bu",
        "ca", "cai", "can", "cang", "cao", "ce", "cen", "ceng", "cha", "chai", "chan", "chang", "chao", "che", "chen", "cheng", "chi", "chong", "chou", "chu", "chua", "chuai", "chuan", "chuang", "chui", "chun", "chuo", "ci", "cong", "cou", "cu", "cuan", "cui", "cun", "cuo",
        "da", "dai", "dan", "dang", "dao", "de", "dei", "den", "deng", "di", "dia", "dian", "diao", "die", "ding", "diu", "dong", "dou", "du", "duan", "dui", "dun", "duo",
        "e", "ei", "en", "eng", "er",
        "fa", "fan", "fang", "fei", "fen", "feng", "fiao", "fo", "fou", "fu",
        "ga", "gai", "gan", "gang", "gao", "ge", "gei", "gen", "geng", "gong", "gou", "gu", "gua", "guai", "guan", "guang", "gui", "gun", "guo",
        "ha", "hai", "han", "hang", "hao", "he", "hei", "hen", "heng", "hong", "hou", "hu", "hua", "huai", "huan", "huang", "hui", "hun", "huo",
        "ji", "jia", "jian", "jiang", "jiao", "jie", "jin", "jing", "jiong", "jiu", "ju", "juan", "jue", "jun",
        "ka", "kai", "kan", "kang", "kao", "ke", "kei", "ken", "keng", "kong", "kou", "ku", "kua", "kuai", "kuan", "kuang", "kui", "kun", "kuo",
        "la", "lai", "lan", "lang", "lao", "le", "lei", "leng", "li", "lia", "lian", "liang", "liao", "lie", "lin", "ling", "liu", "lo", "long", "lou", "lu", "luan", "lue", "lun", "luo", "lv", "lve",
        "ma", "mai", "man", "mang", "mao", "me", "mei", "men", "meng", "mi", "mian", "miao", "mie", "min", "ming", "miu", "mo", "mou", "mu",
        "na", "nai", "nan", "nang", "nao", "ne", "nei", "nen", "neng", "ni", "nian", "niang", "niao", "nie", "nin", "ning", "niu", "nong", "nou", "nu", "nuan", "nue", "nun", "nuo", "nv", "nve",
        "o", "ou",
        "pa", "pai", "pan", "pang", "pao", "pei", "pen", "peng", "pi", "pian", "piao", "pie", "pin", "ping", "po", "pou", "pu",
        "qi", "qia", "qian", "qiang", "qiao", "qie", "qin", "qing", "qiong", "qiu", "qu", "quan", "que", "qun",
        "ran", "rang", "rao", "re", "ren", "reng", "ri", "rong", "rou", "ru", "rua", "ruan", "rui", "run", "ruo",
        "sa", "sai", "san", "sang", "sao", "se", "sen", "seng", "sha", "shai", "shan", "shang", "shao", "she", "shei", "shen", "sheng", "shi", "shou", "shu", "shua", "shuai", "shuan", "shuang", "shui", "shun", "shuo", "si", "song", "sou", "su", "suan", "sui", "sun", "suo",
        "ta", "tai", "tan", "tang", "tao", "te", "tei", "teng", "ti", "tian", "tiao", "tie", "ting", "tong", "tou", "tu", "tuan", "tui", "tun", "tuo",
        "wa", "wai", "wan", "wang", "wei", "wen", "weng", "wo", "wu",
        "xi", "xia", "xian", "xiang", "xiao", "xie", "xin", "xing", "xiong", "xiu", "xu", "xuan", "xue", "xun",
        "ya", "yan", "yang", "yao", "ye", "yi", "yin", "ying", "yo", "yong", "you", "yu", "yuan", "yue", "yun",
        "za", "zai", "zan", "zang", "zao", "ze", "zei", "zen", "zeng", "zha", "zhai", "zhan", "zhang", "zhao", "zhe", "zhei", "zhen", "zheng", "zhi", "zhong", "zhou", "zhu", "zhua", "zhuai", "zhuan", "zhuang", "zhui", "zhun", "zhuo", "zi", "zong", "zou", "zu", "zuan", "zui", "zun", "zuo",
    )

    private val VALID_PREFIXES: Set<String> by lazy {
        HashSet<String>().apply {
            for (syl in VALID_SYLLABLES) {
                for (len in 1 until syl.length) add(syl.substring(0, len))
            }
        }
    }

    /** 去除声调符号并将 ü 归一化为 v。 */
    private fun normalizePinyinToken(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.lowercase()) {
            when (ch) {
                in 'a'..'z' -> sb.append(ch)
                'ā', 'á', 'ǎ', 'à' -> sb.append('a')
                'ō', 'ó', 'ǒ', 'ò' -> sb.append('o')
                'ē', 'é', 'ě', 'è' -> sb.append('e')
                'ī', 'í', 'ǐ', 'ì' -> sb.append('i')
                'ū', 'ú', 'ǔ', 'ù' -> sb.append('u')
                'ǖ', 'ǘ', 'ǚ', 'ǜ', 'ü' -> sb.append('v')
                else -> {}
            }
        }
        return sb.toString()
    }

    private fun toUnit(token: String): Pair<String, String>? {
        val norm = normalizePinyinToken(token)
        if (norm.isEmpty()) return null
        return when {
            norm in VALID_SYLLABLES -> "f" to norm
            norm in VALID_PREFIXES -> "p" to norm
            else -> null
        }
    }

    /**
     * 提取用于知意模型的拼音音节单元列表。
     *
     * 优先级：
     * 1. 若 [preeditText] 是已按空格/`'` 切好的全拼音节（全拼 26 键、九键、双拼显示全拼、18 键回显），直接切分；
     * 2. 若启用了自然码双拼且 preedit 是原始双拼编码（如 `zn ma` / `znma`），自动用自然码表展开为全拼；
     * 3. 若以上无法全部解析为合法音节（例如 18 键紧凑回显或带辅助码），从首选候选的 [firstCandidateComment] 提取读音。
     */
    fun extractUnits(
        preeditText: String,
        inputText: String,
        firstCandidateComment: String,
        doublePinyinScheme: DoublePinyinScheme?,
    ): List<Pair<String, String>> {
        // 去掉尾部辅助码标记（如 "ni hao 辅 ky"）
        val cleanPreedit = preeditText.substringBefore(" 辅 ").trim()

        // 1. 优先解析已分词的 preedit（仅含拉丁字母、声调、空格与单引号时）
        if (cleanPreedit.isNotEmpty() && !cleanPreedit.any { it.code in 0x4E00..0x9FFF }) {
            val tokens = cleanPreedit.split(' ', '\'', '·', '’').filter { it.isNotBlank() }
            if (tokens.isNotEmpty()) {
                val alreadyFullPinyin = tokens.any { normalizePinyinToken(it).length >= 3 }
                // 1a. 先尝试直接当作全拼/简拼
                val direct = tokens.mapNotNull(::toUnit)
                if (direct.size == tokens.size) {
                    if (alreadyFullPinyin || doublePinyinScheme == null) {
                        return direct
                    }
                    val expanded = expandDoublePinyinTokens(tokens, doublePinyinScheme)
                    if (expanded != null) return expanded
                    return direct
                }
                // 1b. 若是双拼方案，按双拼码展开
                if (doublePinyinScheme != null) {
                    val expanded = expandDoublePinyinTokens(tokens, doublePinyinScheme)
                    if (expanded != null) return expanded
                }
            }
        }

        // 2. 尝试从首选候选的拼音注释（如 "ni hao" / "nǐ hǎo"）提取
        if (firstCandidateComment.isNotBlank()) {
            val commentTokens = firstCandidateComment.trim().split(' ', '\'', '·', '’').filter { it.isNotBlank() }
            val parsed = commentTokens.mapNotNull(::toUnit)
            if (parsed.size == commentTokens.size && parsed.isNotEmpty()) {
                return parsed
            }
        }

        // 3. 兜底：若 inputText 是纯字母且为双拼，尝试双拼两两切分
        val rawInput = inputText.lowercase().filter { it in 'a'..'z' }
        if (rawInput.isNotEmpty() && doublePinyinScheme != null) {
            val pairs = rawInput.chunked(2)
            expandDoublePinyinTokens(pairs, doublePinyinScheme)?.let { return it }
        }

        return emptyList()
    }

    /** 仅提取可用于 `choose` 的完整/前缀音节字符串列表（去掉 kind 前缀）。 */
    fun extractSyllables(
        preeditText: String,
        inputText: String,
        firstCandidateComment: String,
        doublePinyinScheme: DoublePinyinScheme?,
    ): List<String> = extractUnits(preeditText, inputText, firstCandidateComment, doublePinyinScheme).map { it.second }

    private val reverseCodeCache = ConcurrentHashMap<String, Map<String, String>>()

    private fun reverseTableFor(scheme: DoublePinyinScheme): Map<String, String> =
        reverseCodeCache.getOrPut(scheme.id) {
            val map = HashMap<String, String>(512)
            for (syl in DoublePinyinScheme.SYLLABLES) {
                val code = scheme.code(syl) ?: continue
                map.putIfAbsent(code, syl)
            }
            map
        }

    private fun expandDoublePinyinTokens(
        tokens: List<String>,
        scheme: DoublePinyinScheme,
    ): List<Pair<String, String>>? {
        val reverse = reverseTableFor(scheme)
        val specialInitialByKey = scheme.initials.entries.associate { (k, v) -> v to k }
        val out = ArrayList<Pair<String, String>>(tokens.size)
        for (raw in tokens) {
            val t = normalizePinyinToken(raw)
            if (t.isEmpty()) return null
            if (t.length == 1) {
                val initial = specialInitialByKey[t[0]] ?: t
                val unit = toUnit(initial) ?: return null
                out.add(unit)
            } else if (t.length == 2) {
                val expanded = reverse[t] ?: return null
                out.add("f" to expanded)
            } else {
                // 超过 2 字母说明 Rime 已经展开成全拼了
                val unit = toUnit(t) ?: return null
                out.add(unit)
            }
        }
        return out.takeIf { it.isNotEmpty() }
    }
}
