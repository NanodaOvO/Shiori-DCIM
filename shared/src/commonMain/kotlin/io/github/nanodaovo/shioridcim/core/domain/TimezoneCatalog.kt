package io.github.nanodaovo.shioridcim.core.domain

/**
 * ============================================================================
 * 全球完整标准时区目录（UTC-12:00 ~ UTC+14:00 全部 38 个标准时区，完整 4 语本地化！）
 *
 * 支持简体中文、繁體中文、English、日本語随界面语言实时切换！
 * ============================================================================
 */
data class TimezoneOption(
    val offsetMinutes: Int,
    val offsetLabel: String,
    val regionsZhCn: String,
    val regionsZhTw: String,
    val regionsEn: String,
    val regionsJa: String,
) {
    fun regionsFor(language: AppLanguage): String = when (language) {
        AppLanguage.ZH_CN -> regionsZhCn
        AppLanguage.ZH_TW -> regionsZhTw
        AppLanguage.EN -> regionsEn
        AppLanguage.JA -> regionsJa
    }

    fun displayText(language: AppLanguage): String = "$offsetLabel  ${regionsFor(language)}"
}

object TimezoneCatalog {
    val ALL: List<TimezoneOption> = listOf(
        TimezoneOption(-720, "UTC-12:00", "贝克岛 / 国际日期变更线西", "貝克島 / 國際換日線西", "Baker Island / IDLW", "ベーカー島 / 国際日付変更線西"),
        TimezoneOption(-660, "UTC-11:00", "美属萨摩亚 / 纽埃", "美屬薩摩亞 / 紐埃", "American Samoa / Niue", "米領サモア / ニウエ"),
        TimezoneOption(-600, "UTC-10:00", "檀香山 / 夏威夷", "檀香山 / 夏威夷", "Honolulu / Hawaii", "ホノルル / ハワイ"),
        TimezoneOption(-570, "UTC-09:30", "马克萨斯群岛", "馬克薩斯群島", "Marquesas Islands", "マルキーズ諸島"),
        TimezoneOption(-540, "UTC-09:00", "安克雷奇 / 阿拉斯加", "安克拉治 / 阿拉斯加", "Anchorage / Alaska", "アンカレッジ / アラスカ"),
        TimezoneOption(-480, "UTC-08:00", "洛杉矶 / 温哥华 / 太平洋时间", "洛杉磯 / 溫哥華 / 太平洋時間", "Los Angeles / Vancouver (PST)", "ロサンゼルス / バンクーバー"),
        TimezoneOption(-420, "UTC-07:00", "丹佛 / 凤凰城 / 山地时间", "丹佛 / 鳳凰城 / 山區時間", "Denver / Phoenix (MST)", "デンバー / フェニックス"),
        TimezoneOption(-360, "UTC-06:00", "芝加哥 / 墨西哥城 / 中部时间", "芝加哥 / 墨西哥城 / 中部時間", "Chicago / Mexico City (CST)", "シカゴ / メキシコシティ"),
        TimezoneOption(-300, "UTC-05:00", "纽约 / 多伦多 / 东部时间", "紐約 / 多倫多 / 東部時間", "New York / Toronto (EST)", "ニューヨーク / トロント"),
        TimezoneOption(-240, "UTC-04:00", "圣地亚哥 / 哈利法克斯 / 大西洋时间", "聖地牙哥 / 哈利法克斯 / 大西洋時間", "Santiago / Halifax (AST)", "サンティアゴ / ハリファックス"),
        TimezoneOption(-210, "UTC-03:30", "圣约翰斯 / 纽芬兰", "聖約翰斯 / 紐芬蘭", "St. John's / Newfoundland", "セントジョンズ / ニューファンドランド"),
        TimezoneOption(-180, "UTC-03:00", "圣保罗 / 布宜诺斯艾利斯", "聖保羅 / 布宜諾斯艾利斯", "Sao Paulo / Buenos Aires", "サンパウロ / ブエノスアイレス"),
        TimezoneOption(-120, "UTC-02:00", "南乔治亚 / 大西洋中部", "南喬治亞 / 大西洋中部", "South Georgia / Mid-Atlantic", "サウスジョージア / 中部大西洋"),
        TimezoneOption(-60, "UTC-01:00", "亚速尔群岛 / 佛得角", "亞速爾群島 / 維德角", "Azores / Cape Verde", "アゾレス諸島 / カーボベルデ"),
        TimezoneOption(0, "UTC+00:00", "伦敦 / 雷克雅未克 / 格林尼治标准", "倫敦 / 雷克雅維克 / 格林威治標準", "London / Reykjavik (UTC/GMT)", "ロンドン / レイキャビク (UTC/GMT)"),
        TimezoneOption(60, "UTC+01:00", "巴黎 / 柏林 / 罗马 / 瑞士", "巴黎 / 柏林 / 羅馬 / 瑞士", "Paris / Berlin / Rome / Zurich", "パリ / ベルリン / ローマ / チューリッヒ"),
        TimezoneOption(120, "UTC+02:00", "雅典 / 开罗 / 赫尔辛基 / 约翰内斯堡", "雅典 / 開羅 / 赫爾辛基 / 約翰尼斯堡", "Athens / Cairo / Helsinki", "アテネ / カイロ / ヘルシンキ"),
        TimezoneOption(180, "UTC+03:00", "莫斯科 / 伊斯坦布尔 / 利雅得", "莫斯科 / 伊斯坦堡 / 利雅德", "Moscow / Istanbul / Riyadh", "モスクワ / イスタンブール / リヤド"),
        TimezoneOption(210, "UTC+03:30", "德黑兰", "德黑蘭", "Tehran", "テヘラン"),
        TimezoneOption(240, "UTC+04:00", "迪拜 / 阿布扎比 / 巴库", "杜拜 / 阿布達比 / 巴庫", "Dubai / Abu Dhabi / Baku", "ドバイ / アブダビ / バクー"),
        TimezoneOption(270, "UTC+04:30", "喀布尔", "喀布爾", "Kabul", "カブール"),
        TimezoneOption(300, "UTC+05:00", "卡拉奇 / 塔什干 / 马尔代夫", "喀拉蚩 / 塔什干 / 馬爾地夫", "Karachi / Tashkent / Maldives", "カラチ / タシュケント / モルディブ"),
        TimezoneOption(330, "UTC+05:30", "新德里 / 孟买 / 科伦坡", "新德里 / 孟買 / 可倫坡", "New Delhi / Mumbai / Colombo", "ニューデリー / ムンバイ / コロンボ"),
        TimezoneOption(345, "UTC+05:45", "加德满都", "加德滿都", "Kathmandu", "カトマンズ"),
        TimezoneOption(360, "UTC+06:00", "达卡 / 阿拉木图", "達卡 / 阿拉木圖", "Dhaka / Almaty", "ダッカ / アルマトイ"),
        TimezoneOption(390, "UTC+06:30", "仰光", "仰光", "Yangon", "ヤンゴン"),
        TimezoneOption(420, "UTC+07:00", "曼谷 / 河内 / 雅加达", "曼谷 / 河內 / 雅加達", "Bangkok / Hanoi / Jakarta", "バンコク / ハノイ / ジャカルタ"),
        TimezoneOption(480, "UTC+08:00", "北京 / 上海 / 香港 / 台北 / 新加坡", "北京 / 上海 / 香港 / 台北 / 新加坡", "Beijing / Shanghai / Hong Kong / Taipei / Singapore", "北京 / 上海 / 香港 / 台北 / シンガポール"),
        TimezoneOption(525, "UTC+08:45", "尤克拉（澳大利亚）", "尤克拉（澳洲）", "Eucla (Australia)", "ユークラ（オーストラリア）"),
        TimezoneOption(540, "UTC+09:00", "东京 / 首尔 / 大阪", "東京 / 首爾 / 大阪", "Tokyo / Seoul / Osaka", "東京 / ソウル / 大阪"),
        TimezoneOption(570, "UTC+09:30", "阿德莱德 / 达尔文", "阿德萊德 / 達爾文", "Adelaide / Darwin", "アデレード / ダーウィン"),
        TimezoneOption(600, "UTC+10:00", "悉尼 / 墨尔本 / 关岛", "雪梨 / 墨爾本 / 關島", "Sydney / Melbourne / Guam", "シドニー / メルボルン / グアム"),
        TimezoneOption(630, "UTC+10:30", "豪勋爵岛", "豪勳爵島", "Lord Howe Island", "ロード・ハウ島"),
        TimezoneOption(660, "UTC+11:00", "所罗门群岛 / 新喀里多尼亚", "索羅門群島 / 新喀里多尼亞", "Solomon Islands / New Caledonia", "ソロモン諸島 / ニューカレドニア"),
        TimezoneOption(720, "UTC+12:00", "奥克兰 / 斐济", "奧克蘭 / 斐濟", "Auckland / Fiji", "オークランド / フィジー"),
        TimezoneOption(765, "UTC+12:45", "查塔姆群岛", "查塔姆群島", "Chatham Islands", "チャタム諸島"),
        TimezoneOption(780, "UTC+13:00", "萨摩亚 / 汤加", "薩摩亞 / 東加", "Samoa / Tonga", "サモア / トンガ"),
        TimezoneOption(840, "UTC+14:00", "莱恩群岛 / 基里巴斯", "萊恩群島 / 吉里巴斯", "Line Islands / Kiribati", "ライン諸島 / キリバス"),
    )

    fun findByOffset(offsetMinutes: Int): TimezoneOption {
        return ALL.firstOrNull { it.offsetMinutes == offsetMinutes }
            ?: TimezoneOption(
                offsetMinutes = offsetMinutes,
                offsetLabel = "UTC${LocalDateTimeParts.formatTzOffset(offsetMinutes)}",
                regionsZhCn = "自定义时区偏移",
                regionsZhTw = "自訂時區偏移",
                regionsEn = "Custom Offset",
                regionsJa = "カスタムオフセット",
            )
    }
}
