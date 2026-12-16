package com.omako.asmr.domain.parser

data class LocalizedTagEntry(
    val id: Int,
    val jpName: String,
    val enName: String
)

object TagLocalizer {

    val TAG_ID_TO_EN: Map<Int, String> by lazy { buildTagIdMap() }
    val TAG_NAME_TO_EN: Map<String, String> by lazy { buildTagNameMap() }

    private val enToCanonicalJpName: Map<String, String> by lazy {
        val out = LinkedHashMap<String, String>()
        for ((nameKey, enVal) in TAG_NAME_TO_EN) {
            if (!out.containsKey(enVal)) {
                val hasNonAscii = nameKey.any { it.code > 127 }
                if (hasNonAscii) {
                    out[enVal] = nameKey
                }
            }
        }
        out
    }

    fun localize(tagId: Int, defaultName: String = ""): String {
        if (tagId > 0) {
            val en = TAG_ID_TO_EN[tagId]
            if (!en.isNullOrEmpty()) return en
        }
        if (defaultName.isNotBlank()) {
            val en = TAG_NAME_TO_EN[defaultName.trim().lowercase()]
            if (!en.isNullOrEmpty()) return en
        }
        return defaultName
    }

    fun getAllTags(): List<LocalizedTagEntry> {
        val seen = HashSet<String>()
        val items = ArrayList<LocalizedTagEntry>()
        for ((tid, en) in TAG_ID_TO_EN) {
            if (en.isNotEmpty() && en.all { it.code < 128 } && seen.add(en)) {
                val jp = enToCanonicalJpName[en] ?: en
                items.add(LocalizedTagEntry(id = tid, jpName = jp, enName = en))
            }
        }
        items.sortBy { it.enName.lowercase() }
        return items
    }

    fun findTagIdByName(name: String?): Int? {
        val key = name?.trim()?.lowercase().orEmpty()
        if (key.isEmpty()) return null
        for ((tid, en) in TAG_ID_TO_EN) {
            if (en.equals(key, ignoreCase = true)) return tid
        }
        return null
    }

    private fun buildTagIdMap(): Map<Int, String> = HashMap<Int, String>(400).apply {
        put(1, "School / Academy")
        put(2, "Office / Workplace")
        put(3, "Outdoor")
        put(4, "Lovey Dovey / Sweet Love")
        put(5, "Gag / Joke")
        put(6, "Decadent / Immoral")
        put(7, "Comedy")
        put(8, "Slice of Life / Daily Living")
        put(9, "Military")
        put(10, "SF")
        put(11, "Sports")
        put(12, "Fighting / Martial Arts")
        put(13, "Heartwarming")
        put(14, "Lovers")
        put(15, "Serious")
        put(16, "Fantasy")
        put(17, "Epic / Historical")
        put(19, "Horror")
        put(20, "Cat Fight")
        put(22, "Suspense")
        put(24, "Violence")
        put(25, "ヤキモチ")
        put(26, "Occult")
        put(27, "Teens Love")
        put(28, "Age Disparity")
        put(29, "Magic")
        put(30, "芸能")
        put(31, "Living Together")
        put(32, "Pure Love")
        put(33, "Ephebophilia / Shonen-ai")
        put(34, "War / Battlefield")
        put(35, "Peeing Oneself")
        put(37, "Boys' Love")
        put(39, "年下攻")
        put(40, "Aggressive (Submissive)")
        put(42, "Totally (Dominant)")
        put(43, "Strong Willed (Dominant)")
        put(44, "Totally (Submissive)")
        put(46, "Harem")
        put(47, "Yaoi")
        put(48, "Cuckoldry (Netorare)")
        put(49, "Clothed")
        put(50, "Chirarism (Peeping)")
        put(51, "Moe")
        put(52, "Hot / Burning")
        put(53, "Wholesome")
        put(54, "ベタ/コテコテ")
        put(55, "Emotional / Touching")
        put(56, "Healing")
        put(57, "Plain / Nonpersisting")
        put(58, "Totally Happy")
        put(59, "Tsundere")
        put(60, "Woman's Viewpoint")
        put(61, "Depression / Depressing")
        put(62, "Legs")
        put(63, "Buttocks")
        put(64, "Fetish")
        put(65, "Breasts")
        put(66, "Abnormal / Perverted")
        put(67, "アブノーマル")
        put(68, "Dirty Talk")
        put(69, "Lots of White Cream / Juices")
        put(70, "Successive Orgasms")
        put(71, "Cross-section View")
        put(73, "Anime")
        put(74, "Uniform")
        put(75, "Sailor-style Uniform")
        put(76, "PE Uniform")
        put(77, "Swimwear")
        put(78, "Maid")
        put(79, "Nurse")
        put(80, "Shrine Maiden")
        put(81, "Army Uniform")
        put(82, "Underwear")
        put(83, "Panties")
        put(85, "Gothic Lolita")
        put(86, "Cosplay")
        put(87, "Bondage")
        put(88, "Bloomers / Buruma")
        put(90, "Short Skirt")
        put(91, "Kimono / Japanese Clothes")
        put(92, "Apron")
        put(93, "Rubber")
        put(94, "Leotard")
        put(96, "Sister / Nun")
        put(98, "Waitress")
        put(99, "Bunny Girl")
        put(100, "Leggings")
        put(101, "Knee Socks")
        put(102, "Stockings")
        put(104, "School Swimwear")
        put(105, "Suit")
        put(107, "Garter")
        put(111, "Cross-dressing as a Woman")
        put(112, "Vanilla Sex")
        put(113, "Rape")
        put(114, "Coercion / Compulsion")
        put(115, "Reverse Rape")
        put(116, "Orgy Sex")
        put(117, "Erotic Sexual Denial")
        put(118, "Lesbian")
        put(119, "Gay")
        put(120, "Incest")
        put(121, "Gangbang")
        put(122, "Breast Sex")
        put(123, "Consensual Sex")
        put(124, "Hand Job")
        put(125, "Foot Job")
        put(126, "Bukkake")
        put(127, "Facial Cumshot")
        put(128, "Internal Cumshot")
        put(129, "Pregnancy / Impregnation")
        put(130, "Breast Milk")
        put(131, "Milking")
        put(132, "Childbirth")
        put(133, "Egg Laying")
        put(134, "Violation")
        put(135, "Masturbation")
        put(136, "SM")
        put(137, "Sexual Bondage")
        put(138, "Blowjob / Fellatio")
        put(139, "Molestation")
        put(140, "Sexual Training")
        put(141, "変態")
        put(142, "Naughty / Lewd")
        put(143, "Outdoor Exposure")
        put(144, "Verbal Humiliation")
        put(145, "Outdoor Sex")
        put(146, "Restraint")
        put(147, "Slave")
        put(148, "Enema")
        put(149, "Shame / Humiliation")
        put(150, "恥辱")
        put(151, "Captivity")
        put(152, "Tease")
        put(153, "Tickling")
        put(154, "Fiendish / Brutal")
        put(155, "Upskirt / Spy Photo")
        put(156, "Submissive Man")
        put(157, "Hypnosis")
        put(158, "Yuri / Girls Love")
        put(159, "Urination / Peeing")
        put(160, "Anal")
        put(161, "Scatology")
        put(162, "Tentacle")
        put(163, "Bestiality")
        put(164, "Machine Sex")
        put(165, "Stretch / Expansion")
        put(166, "Short Hair")
        put(167, "Long Hair")
        put(170, "Blonde Hair")
        put(171, "Black Hair")
        put(173, "Ponytail")
        put(174, "Twin Tail")
        put(175, "Nekomimi (Cat Ears)")
        put(176, "Animal Ears")
        put(177, "Tall Person")
        put(178, "Slender")
        put(179, "Voluptuous / Plump")
        put(180, "羽根")
        put(181, "Muscular")
        put(182, "Big Breasts")
        put(183, "Tiny Breasts")
        put(184, "Multi- / Monster- / Mega-breasts")
        put(185, "Nipples / Areola")
        put(186, "Pregnant Woman")
        put(187, "Tsurupeta")
        put(188, "No Pubic Hair")
        put(189, "Pubic Hair / Armpit Hair")
        put(190, "Futanari / Hermaphrodite")
        put(191, "Large Cock")
        put(192, "Virgin Male")
        put(193, "Virgin Female")
        put(194, "Supersize")
        put(195, "しっぽ")
        put(196, "Dialect (Language)")
        put(197, "Boyish Girl")
        put(198, "Expressionless / Deadpan")
        put(199, "Bizarre / Eccentric")
        put(200, "Body Modification")
        put(201, "Torture")
        put(202, "Fisting / Fist Sex")
        put(203, "Nipple Penetration")
        put(204, "Blood / Bleeding")
        put(205, "Madness")
        put(206, "Girl")
        put(207, "Loli")
        put(208, "Puni")
        put(209, "Senior")
        put(210, "Boy")
        put(211, "Shota")
        put(212, "Younger Sister")
        put(213, "Mother")
        put(214, "Younger Stepsister")
        put(215, "Daughter")
        put(216, "Stepmother")
        put(217, "Older Stepsister")
        put(218, "Mature Woman / MILF")
        put(219, "Married Woman")
        put(220, "Oneesan / Older Girl / Older Sister")
        put(221, "Married Person")
        put(222, "Childhood Friend")
        put(223, "Twins")
        put(224, "School Nurse")
        put(225, "Female Doctor")
        put(226, "Female Teacher")
        put(227, "Teacher")
        put(229, "先輩")
        put(230, "Salaried Worker")
        put(231, "Host")
        put(232, "Office Lady")
        put(233, "Warrior")
        put(234, "Queen / Princess")
        put(235, "Elf / Fairy")
        put(237, "Angel / Demon")
        put(238, "同性愛者")
        put(239, "Ghost")
        put(240, "Magical Girl")
        put(241, "Magician / Witch")
        put(242, "Upper-class Girl")
        put(243, "Youkai")
        put(244, "Shemale")
        put(245, "Sex Change / Transsexual")
        put(246, "Natural Airhead")
        put(247, "電波")
        put(248, "Intellectual")
        put(249, "Personification")
        put(250, "Feminization")
        put(251, "Kemo / Animalization / Transfur")
        put(254, "Robot / Android")
        put(255, "Glasses")
        put(256, "Collar / Chain / Restraints")
        put(257, "Foreign Objects")
        put(258, "Socks")
        put(260, "Piercings / Accessories")
        put(262, "Whip / Rope / Candle")
        put(263, "Toys")
        put(265, "Drugs")
        put(266, "Lotion")
        put(268, "Sisters")
        put(269, "Transforming Girl")
        put(270, "Gekokujo (the lower rules the higher)")
        put(271, "Reversible")
        put(272, "Crime / Gangster")
        put(274, "Older Brother")
        put(275, "Younger Brother")
        put(276, "Father")
        put(278, "Diligent (Submissive)")
        put(279, "Younger (Dominant)")
        put(281, "Classmate / Colleague")
        put(282, "Strong Willed (Submissive)")
        put(283, "Lordly Manner (Dominant)")
        put(284, "Police / Detective")
        put(285, "Junior / Senior (at work, school, etc)")
        put(286, "Mischievous (Submissive)")
        put(287, "Weak Willed (Dominant)")
        put(288, "Master and Servant")
        put(289, "Seductive (Submissive)")
        put(290, "Cool Attitude (Dominant)")
        put(291, "Middle Aged (Submissive)")
        put(292, "Cool Attitude (Submissive)")
        put(293, "Butler")
        put(295, "Softcore Eroticism")
        put(296, "Serial Product")
        put(298, "Mystery")
        put(299, "Diaper")
        put(300, "Vore")
        put(301, "Train")
        put(302, "Cuckoldry (Netori)")
        put(303, "Otoko no ko")
        put(304, "大叔")
        put(306, "あまあま")
        put(307, "無理矢理")
        put(308, "Cooking / Gourmet")
        put(309, "Anthology")
        put(310, "Critical Essay")
        put(311, "Touch / Feel")
        put(312, "Clothes Changing / Dress up")
        put(313, "Ryona / Brutal")
        put(314, "Hypnotic Voice")
        put(315, "Real Elder Sister")
        put(316, "Yandere")
        put(317, "Nonhuman / Monster Girl")
        put(318, "Company President")
        put(319, "Doctor")
        put(321, "Tanned Skin / Suntan")
        put(322, "Phimosis")
        put(323, "Ahegao / Gapeface")
        put(324, "Interspecies Sex")
        put(325, "Corrupted Morals")
        put(326, "Brainwashing")
        put(399, "Seinen")
        put(400, "Student")
        put(401, "Blue-collar Worker")
        put(405, "Wrestler / Fighter")
        put(409, "Entertainer / Idol / Model")
        put(411, "Jock / Athlete / Sports")
        put(412, "Foreigner")
        put(413, "Playboy")
        put(414, "Zombie")
        put(415, "Gal")
        put(416, "Bitch / Slut")
        put(419, "Delinquent / Hoodlum")
        put(420, "Reverse Harem")
        put(422, "Egocentric")
        put(423, "Uncle / Stepfather")
        put(424, "Boss")
        put(425, "Arab")
        put(426, "Male Pregnancy / Delivery")
        put(427, "Prince / Royalty")
        put(432, "Female Protagonist")
        put(433, "No Reverse")
        put(434, "男無")
        put(436, "出会い")
        put(437, "First Experience")
        put(438, "Cohabitation")
        put(440, "Cheating / Adultery")
        put(441, "Non-fiction / Real Story")
        put(442, "Ear Cleaning")
        put(443, "Possession")
        put(444, "Time Stopping")
        put(445, "Petrifaction")
        put(446, "Prostitution / Paid Dating")
        put(447, "Sex Industry / Soapland")
        put(448, "Coquettish / Seduction")
        put(450, "Shonen Manga")
        put(451, "Shojo Manga")
        put(452, "Seinen Manga")
        put(453, "Josei Manga")
        put(454, "Animal / Pet")
        put(455, "Love Comedy / Romcom")
        put(461, "Urethra")
        put(462, "Heterosexual / Nonke")
        put(463, "Bisexual")
        put(464, "Spanking")
        put(465, "Mob Sex")
        put(472, "Stout and Sturdy")
        put(473, "Chubby / Fat")
        put(478, "Short Hair (Male)")
        put(484, "Gut Punch")
        put(486, "Widow")
        put(487, "Irrumatio")
        put(488, "Oral Cumshot")
        put(489, "Cum Swallowing")
        put(490, "Insect Sex")
        put(491, "女性向")
        put(493, "Omegaverse")
        put(494, "Romance")
        put(495, "Sleep Sex")
        put(496, "Binaural")
        put(497, "ASMR")
        put(499, "Cunnilingus")
        put(500, "Ear Licking")
        put(501, "Squirting / Gushing")
        put(502, "Male Protagonist")
        put(503, "Whispering")
        put(504, "Elder Girl x Younger Boy")
        put(505, "Kunoichi (Ninja Girl)")
        put(506, "Succubus / Incubus")
        put(507, "Technical Book")
        put(508, "TRPG")
        put(509, "3D Works")
        put(510, "RPG Maker")
        put(512, "Touhou Project")
        put(513, "VTuber")
        put(514, "Guided Masturbation")
        put(515, "Compilation")
        put(516, "TRPGシナリオ")
        put(519, "Isekai")
        put(520, "Villainess")
        put(521, "Clingy (Dominant)")
        put(522, "Fem-corruption")
        put(523, "Nipple Teasing")
        put(524, "Vulgar Moans")
        put(525, "Mesugaki")
        put(526, "Pleasure Corruption")
        put(527, "Clit Teasing")
        put(528, "No Penetrative Sex")
        put(529, "Cuckoldry (Netorase)")
        put(530, "Reverse Cuckoldry")
        put(531, "Lolibaba")
        put(532, "Reverse Anal")
        put(533, "Battle Fuck")
        put(534, "Younger Boy x Elder Girl")
        put(536, "Femdom")
        put(537, "Pectorals / Man Boobs")
        put(538, "Mommie")
        put(539, "Body Size Disparity")
        put(540, "Babyplay")
        put(541, "Beastkin")
        put(573, "儿童绘本")
        put(580, "铁路")
        put(583, "占卜")
        put(588, "素材集")
        put(612, "自我启发")
        put(634, "有声书")
        put(636, "Co-sleeping")
        put(637, "Kissing")
        put(638, "Ear Blowing")
        put(639, "Sleep Induction")
        put(641, "Burping")
        put(642, "Sensory Deprivation")
        put(643, "Personality Excretion")
        put(644, "BSS / Thwarted Love")
        put(645, "Partner Swapping")
        put(646, "Glans Stimulation")
        put(648, "Womb Tattoo / Lust Crest")
        put(649, "Moan Imitation")
        put(651, "Formal Speech")
        put(652, "Infatuation")
        put(653, "Mutual Unrequited Love")
        put(658, "Power Bottom")
        put(659, "Massage")
        put(660, "Languid")
        put(661, "Altered Sense of Normal")
        put(662, "Non-human")
        put(10000, "AI")
        put(10001, "乙女向")
    }

    private fun buildTagNameMap(): Map<String, String> = HashMap<String, String>(1200).apply {
        addNamePart1(this)
        addNamePart2(this)
        addNamePart3(this)
    }

    private fun addNamePart1(m: MutableMap<String, String>) {
        m["学校/学園"] = "School / Academy"
        m["学校/学园"] = "School / Academy"
        m["學校/學園"] = "School / Academy"
        m["school / academy"] = "School / Academy"
        m["オフィス/職場"] = "Office / Workplace"
        m["办公室/职场"] = "Office / Workplace"
        m["辦公室/職場"] = "Office / Workplace"
        m["office / workplace"] = "Office / Workplace"
        m["屋外"] = "Outdoor"
        m["室外"] = "Outdoor"
        m["outdoor"] = "Outdoor"
        m["ラブラブ/あまあま"] = "Lovey Dovey / Sweet Love"
        m["亲热/甜蜜"] = "Lovey Dovey / Sweet Love"
        m["親熱/甜蜜"] = "Lovey Dovey / Sweet Love"
        m["lovey dovey / sweet love"] = "Lovey Dovey / Sweet Love"
        m["ギャグ"] = "Gag / Joke"
        m["搞笑"] = "Gag / Joke"
        m["gag / joke"] = "Gag / Joke"
        m["退廃/背徳/インモラル"] = "Decadent / Immoral"
        m["颓废/背德"] = "Decadent / Immoral"
        m["頹廢/背德"] = "Decadent / Immoral"
        m["decadent / immoral"] = "Decadent / Immoral"
        m["コメディ"] = "Comedy"
        m["喜剧"] = "Comedy"
        m["喜劇"] = "Comedy"
        m["comedy"] = "Comedy"
        m["日常/生活"] = "Slice of Life / Daily Living"
        m["slice of life / daily living"] = "Slice of Life / Daily Living"
        m["ミリタリー"] = "Military"
        m["军事"] = "Military"
        m["軍事"] = "Military"
        m["military"] = "Military"
        m["sf"] = "SF"
        m["科幻"] = "SF"
        m["スポーツ"] = "Sports"
        m["运动/体育"] = "Sports"
        m["運動/體育"] = "Sports"
        m["sports"] = "Sports"
        m["格闘"] = "Fighting / Martial Arts"
        m["格斗"] = "Fighting / Martial Arts"
        m["格鬥"] = "Fighting / Martial Arts"
        m["fighting / martial arts"] = "Fighting / Martial Arts"
        m["ほのぼの"] = "Heartwarming"
        m["温馨"] = "Heartwarming"
        m["溫馨"] = "Heartwarming"
        m["heartwarming"] = "Heartwarming"
        m["恋人同士"] = "Lovers"
        m["情侣"] = "Lovers"
        m["情侶"] = "Lovers"
        m["lovers"] = "Lovers"
        m["シリアス"] = "Serious"
        m["严肃/沉重"] = "Serious"
        m["嚴肅/沉重"] = "Serious"
        m["serious"] = "Serious"
        m["ファンタジー"] = "Fantasy"
        m["奇幻"] = "Fantasy"
        m["fantasy"] = "Fantasy"
        m["歴史/時代物"] = "Epic / Historical"
        m["历史/古风"] = "Epic / Historical"
        m["歷史/古風"] = "Epic / Historical"
        m["epic / historical"] = "Epic / Historical"
        m["ホラー"] = "Horror"
        m["恐怖"] = "Horror"
        m["horror"] = "Horror"
        m["キャットファイト"] = "Cat Fight"
        m["女子搏斗"] = "Cat Fight"
        m["女子搏鬥"] = "Cat Fight"
        m["cat fight"] = "Cat Fight"
        m["サスペンス"] = "Suspense"
        m["悬疑"] = "Suspense"
        m["懸疑"] = "Suspense"
        m["suspense"] = "Suspense"
        m["バイオレンス"] = "Violence"
        m["暴力"] = "Violence"
        m["violence"] = "Violence"
        m["ヤキモチ"] = "ヤキモチ"
        m["オカルト"] = "Occult"
        m["超自然现象"] = "Occult"
        m["超自然現象"] = "Occult"
        m["occult"] = "Occult"
        m["teens love"] = "Teens Love"
        m["tl"] = "Teens Love"
        m["歳の差"] = "Age Disparity"
        m["年龄差"] = "Age Disparity"
        m["年齡差"] = "Age Disparity"
        m["age disparity"] = "Age Disparity"
        m["魔法"] = "Magic"
        m["magic"] = "Magic"
        m["芸能"] = "芸能"
        m["同居"] = "Living Together"
        m["living together"] = "Living Together"
        m["純愛"] = "Pure Love"
        m["纯爱"] = "Pure Love"
        m["pure love"] = "Pure Love"
        m["耽美"] = "Ephebophilia / Shonen-ai"
        m["ephebophilia / shonen-ai"] = "Ephebophilia / Shonen-ai"
        m["戦場"] = "War / Battlefield"
        m["战场"] = "War / Battlefield"
        m["戰場"] = "War / Battlefield"
        m["war / battlefield"] = "War / Battlefield"
        m["おもらし"] = "Peeing Oneself"
        m["失禁"] = "Peeing Oneself"
        m["peeing oneself"] = "Peeing Oneself"
        m["bl/男同性恋"] = "Boys' Love"
        m["bl"] = "Boys' Love"
        m["boys' love"] = "Boys' Love"
        m["年下攻"] = "年下攻"
        m["襲い受"] = "Aggressive (Submissive)"
        m["侵犯受"] = "Aggressive (Submissive)"
        m["aggressive (submissive)"] = "Aggressive (Submissive)"
        m["総攻"] = "Totally (Dominant)"
        m["总攻"] = "Totally (Dominant)"
        m["總攻"] = "Totally (Dominant)"
        m["totally (dominant)"] = "Totally (Dominant)"
        m["強気攻"] = "Strong Willed (Dominant)"
        m["强气攻"] = "Strong Willed (Dominant)"
        m["強氣攻"] = "Strong Willed (Dominant)"
        m["strong willed (dominant)"] = "Strong Willed (Dominant)"
        m["総受"] = "Totally (Submissive)"
        m["总受"] = "Totally (Submissive)"
        m["總受"] = "Totally (Submissive)"
        m["totally (submissive)"] = "Totally (Submissive)"
        m["ハーレム"] = "Harem"
        m["后宫"] = "Harem"
        m["後宮"] = "Harem"
        m["harem"] = "Harem"
        m["やおい"] = "Yaoi"
        m["男同性恋"] = "Yaoi"
        m["男同性戀"] = "Yaoi"
        m["yaoi"] = "Yaoi"
        m["寝取られ"] = "Cuckoldry (Netorare)"
        m["被ntr(苦主视角)"] = "Cuckoldry (Netorare)"
        m["被ntr(苦主視角)"] = "Cuckoldry (Netorare)"
        m["cuckoldry (netorare)"] = "Cuckoldry (Netorare)"
        m["着衣"] = "Clothed"
        m["着衣/穿衣"] = "Clothed"
        m["clothed"] = "Clothed"
        m["チラリズム"] = "Chirarism (Peeping)"
        m["走光"] = "Chirarism (Peeping)"
        m["chirarism (peeping)"] = "Chirarism (Peeping)"
        m["萌え"] = "Moe"
        m["萌"] = "Moe"
        m["moe"] = "Moe"
        m["燃え"] = "Hot / Burning"
        m["燃"] = "Hot / Burning"
        m["hot / burning"] = "Hot / Burning"
        m["健全"] = "Wholesome"
        m["wholesome"] = "Wholesome"
        m["ベタ/コテコテ"] = "ベタ/コテコテ"
        m["感動"] = "Emotional / Touching"
        m["感动"] = "Emotional / Touching"
        m["emotional / touching"] = "Emotional / Touching"
        m["癒し"] = "Healing"
        m["治愈"] = "Healing"
        m["治癒"] = "Healing"
        m["healing"] = "Healing"
        m["淡白/あっさり"] = "Plain / Nonpersisting"
        m["平淡/冷淡"] = "Plain / Nonpersisting"
        m["plain / nonpersisting"] = "Plain / Nonpersisting"
        m["オールハッピー"] = "Totally Happy"
        m["皆大欢喜"] = "Totally Happy"
        m["皆大歡喜"] = "Totally Happy"
        m["totally happy"] = "Totally Happy"
        m["ツンデレ"] = "Tsundere"
        m["傲娇"] = "Tsundere"
        m["傲嬌"] = "Tsundere"
        m["tsundere"] = "Tsundere"
        m["女性視点"] = "Woman's Viewpoint"
        m["女性视角"] = "Woman's Viewpoint"
        m["女性視角"] = "Woman's Viewpoint"
        m["woman's viewpoint"] = "Woman's Viewpoint"
        m["鬱"] = "Depression / Depressing"
        m["致郁"] = "Depression / Depressing"
        m["致鬱"] = "Depression / Depressing"
        m["depression / depressing"] = "Depression / Depressing"
        m["脚"] = "Legs"
        m["腿/足"] = "Legs"
        m["legs"] = "Legs"
        m["お尻/ヒップ"] = "Buttocks"
        m["臀部/屁股"] = "Buttocks"
        m["buttocks"] = "Buttocks"
        m["フェチ"] = "Fetish"
        m["癖好/性趣"] = "Fetish"
        m["fetish"] = "Fetish"
        m["おっぱい"] = "Breasts"
        m["胸部/奶子"] = "Breasts"
        m["breasts"] = "Breasts"
        m["マニアック/変態"] = "Abnormal / Perverted"
        m["特殊癖好/变态"] = "Abnormal / Perverted"
        m["特殊癖好/變態"] = "Abnormal / Perverted"
        m["abnormal / perverted"] = "Abnormal / Perverted"
        m["アブノーマル"] = "アブノーマル"
        m["淫語"] = "Dirty Talk"
        m["淫语"] = "Dirty Talk"
        m["dirty talk"] = "Dirty Talk"
        m["汁/液大量"] = "Lots of White Cream / Juices"
        m["大量汁/液"] = "Lots of White Cream / Juices"
        m["lots of white cream / juices"] = "Lots of White Cream / Juices"
        m["連続絶頂"] = "Successive Orgasms"
        m["连续高潮"] = "Successive Orgasms"
        m["連續高潮"] = "Successive Orgasms"
        m["successive orgasms"] = "Successive Orgasms"
        m["断面図"] = "Cross-section View"
        m["断面图"] = "Cross-section View"
        m["斷面圖"] = "Cross-section View"
        m["cross-section view"] = "Cross-section View"
        m["アニメ"] = "Anime"
        m["动画"] = "Anime"
        m["動畫"] = "Anime"
        m["anime"] = "Anime"
        m["制服"] = "Uniform"
        m["uniform"] = "Uniform"
        m["セーラー服"] = "Sailor-style Uniform"
        m["水手服"] = "Sailor-style Uniform"
        m["sailor-style uniform"] = "Sailor-style Uniform"
        m["体操着"] = "PE Uniform"
        m["体操服"] = "PE Uniform"
        m["體操服"] = "PE Uniform"
        m["pe uniform"] = "PE Uniform"
        m["水着"] = "Swimwear"
        m["泳装"] = "Swimwear"
        m["泳裝"] = "Swimwear"
        m["swimwear"] = "Swimwear"
        m["メイド"] = "Maid"
        m["女仆"] = "Maid"
        m["女僕"] = "Maid"
        m["maid"] = "Maid"
        m["ナース"] = "Nurse"
        m["护士"] = "Nurse"
        m["護士"] = "Nurse"
        m["nurse"] = "Nurse"
        m["巫女"] = "Shrine Maiden"
        m["shrine maiden"] = "Shrine Maiden"
        m["軍服"] = "Army Uniform"
        m["军服"] = "Army Uniform"
        m["army uniform"] = "Army Uniform"
        m["下着"] = "Underwear"
        m["内衣"] = "Underwear"
        m["內衣"] = "Underwear"
        m["underwear"] = "Underwear"
        m["パンツ"] = "Panties"
        m["内裤"] = "Panties"
        m["內褲"] = "Panties"
        m["panties"] = "Panties"
        m["ゴスロリ"] = "Gothic Lolita"
        m["哥特萝莉"] = "Gothic Lolita"
        m["哥特蘿莉"] = "Gothic Lolita"
        m["gothic lolita"] = "Gothic Lolita"
        m["コスプレ"] = "Cosplay"
        m["cosplay/角色扮演"] = "Cosplay"
        m["cosplay"] = "Cosplay"
        m["ボンデージ"] = "Bondage"
        m["拘束服"] = "Bondage"
        m["bondage"] = "Bondage"
        m["ブルマ"] = "Bloomers / Buruma"
        m["校园体操服"] = "Bloomers / Buruma"
        m["校園體操服"] = "Bloomers / Buruma"
        m["bloomers / buruma"] = "Bloomers / Buruma"
        m["ミニスカ"] = "Short Skirt"
        m["迷你裙"] = "Short Skirt"
        m["short skirt"] = "Short Skirt"
        m["着物/和服"] = "Kimono / Japanese Clothes"
        m["浴衣/和服"] = "Kimono / Japanese Clothes"
        m["kimono / japanese clothes"] = "Kimono / Japanese Clothes"
        m["エプロン"] = "Apron"
        m["围裙"] = "Apron"
        m["圍裙"] = "Apron"
        m["apron"] = "Apron"
        m["ラバー"] = "Rubber"
        m["胶衣"] = "Rubber"
        m["膠衣"] = "Rubber"
        m["rubber"] = "Rubber"
        m["レオタード"] = "Leotard"
        m["紧身衣/舞蹈服"] = "Leotard"
        m["緊身衣/舞蹈服"] = "Leotard"
        m["leotard"] = "Leotard"
        m["シスター"] = "Sister / Nun"
        m["修女"] = "Sister / Nun"
        m["sister / nun"] = "Sister / Nun"
        m["ウェイトレス"] = "Waitress"
        m["侍女"] = "Waitress"
        m["waitress"] = "Waitress"
        m["バニーガール"] = "Bunny Girl"
        m["兔女郎"] = "Bunny Girl"
        m["bunny girl"] = "Bunny Girl"
        m["スパッツ"] = "Leggings"
        m["紧身裤/运动短裤"] = "Leggings"
        m["緊身褲/運動短褲"] = "Leggings"
        m["leggings"] = "Leggings"
        m["ニーソックス"] = "Knee Socks"
        m["过膝袜"] = "Knee Socks"
        m["過膝襪"] = "Knee Socks"
        m["knee socks"] = "Knee Socks"
        m["ストッキング"] = "Stockings"
        m["丝袜"] = "Stockings"
        m["絲襪"] = "Stockings"
        m["stockings"] = "Stockings"
        m["スクール水着"] = "School Swimwear"
        m["死库水/校园泳装"] = "School Swimwear"
        m["死庫水/校園泳裝"] = "School Swimwear"
        m["school swimwear"] = "School Swimwear"
        m["スーツ"] = "Suit"
        m["西装"] = "Suit"
        m["西裝"] = "Suit"
        m["suit"] = "Suit"
        m["ガーター"] = "Garter"
        m["吊带袜"] = "Garter"
        m["吊帶襪"] = "Garter"
        m["garter"] = "Garter"
        m["女装"] = "Cross-dressing as a Woman"
        m["女裝"] = "Cross-dressing as a Woman"
        m["cross-dressing as a woman"] = "Cross-dressing as a Woman"
        m["ノーマルプレイ"] = "Vanilla Sex"
        m["正常玩法"] = "Vanilla Sex"
        m["vanilla sex"] = "Vanilla Sex"
        m["レイプ"] = "Rape"
        m["强奸"] = "Rape"
        m["強姦"] = "Rape"
        m["rape"] = "Rape"
        m["強制/無理矢理"] = "Coercion / Compulsion"
        m["强制/硬上"] = "Coercion / Compulsion"
        m["強制/硬上"] = "Coercion / Compulsion"
        m["coercion / compulsion"] = "Coercion / Compulsion"
        m["逆レイプ"] = "Reverse Rape"
        m["逆强奸/女上男"] = "Reverse Rape"
        m["逆強姦/女上男"] = "Reverse Rape"
        m["reverse rape"] = "Reverse Rape"
        m["複数プレイ/乱交"] = "Orgy Sex"
        m["多p/乱交"] = "Orgy Sex"
        m["多p/亂交"] = "Orgy Sex"
        m["orgy sex"] = "Orgy Sex"
        m["放置プレイ"] = "Erotic Sexual Denial"
        m["erotic sexual denial"] = "Erotic Sexual Denial"
        m["レズ/女同士"] = "Lesbian"
        m["蕾丝/女同"] = "Lesbian"
        m["蕾絲/女同"] = "Lesbian"
        m["lesbian"] = "Lesbian"
        m["ゲイ/男同士"] = "Gay"
        m["gay/男同"] = "Gay"
        m["gay"] = "Gay"
        m["近親相姦"] = "Incest"
        m["近亲相奸"] = "Incest"
        m["incest"] = "Incest"
        m["輪姦"] = "Gangbang"
        m["轮奸"] = "Gangbang"
        m["gangbang"] = "Gangbang"
        m["パイズリ"] = "Breast Sex"
        m["乳交"] = "Breast Sex"
        m["breast sex"] = "Breast Sex"
        m["和姦"] = "Consensual Sex"
        m["通奸/和奸"] = "Consensual Sex"
        m["通姦/和姦"] = "Consensual Sex"
        m["consensual sex"] = "Consensual Sex"
        m["手コキ"] = "Hand Job"
        m["手交"] = "Hand Job"
        m["hand job"] = "Hand Job"
        m["足コキ"] = "Foot Job"
        m["足交"] = "Foot Job"
        m["foot job"] = "Foot Job"
        m["ぶっかけ"] = "Bukkake"
        m["外射"] = "Bukkake"
        m["bukkake"] = "Bukkake"
        m["顔射"] = "Facial Cumshot"
        m["颜射"] = "Facial Cumshot"
        m["顏射"] = "Facial Cumshot"
        m["facial cumshot"] = "Facial Cumshot"
        m["中出し"] = "Internal Cumshot"
        m["内射/中出"] = "Internal Cumshot"
        m["內射/中出"] = "Internal Cumshot"
        m["internal cumshot"] = "Internal Cumshot"
        m["妊娠/孕ませ"] = "Pregnancy / Impregnation"
        m["怀孕"] = "Pregnancy / Impregnation"
        m["懷孕"] = "Pregnancy / Impregnation"
        m["pregnancy / impregnation"] = "Pregnancy / Impregnation"
        m["母乳"] = "Breast Milk"
        m["breast milk"] = "Breast Milk"
        m["搾乳"] = "Milking"
        m["挤奶"] = "Milking"
        m["擠奶"] = "Milking"
        m["milking"] = "Milking"
        m["出産"] = "Childbirth"
        m["分娩"] = "Childbirth"
        m["childbirth"] = "Childbirth"
        m["産卵"] = "Egg Laying"
        m["产卵"] = "Egg Laying"
        m["產卵"] = "Egg Laying"
        m["egg laying"] = "Egg Laying"
    }

    private fun addNamePart2(m: MutableMap<String, String>) {
        m["陵辱"] = "Violation"
        m["凌辱"] = "Violation"
        m["violation"] = "Violation"
        m["オナニー"] = "Masturbation"
        m["自慰"] = "Masturbation"
        m["masturbation"] = "Masturbation"
        m["sm"] = "SM"
        m["緊縛"] = "Sexual Bondage"
        m["捆绑/紧缚"] = "Sexual Bondage"
        m["捆綁/緊縛"] = "Sexual Bondage"
        m["sexual bondage"] = "Sexual Bondage"
        m["フェラチオ"] = "Blowjob / Fellatio"
        m["口交"] = "Blowjob / Fellatio"
        m["blowjob / fellatio"] = "Blowjob / Fellatio"
        m["痴漢"] = "Molestation"
        m["痴汉"] = "Molestation"
        m["癡漢"] = "Molestation"
        m["molestation"] = "Molestation"
        m["調教"] = "Sexual Training"
        m["调教"] = "Sexual Training"
        m["sexual training"] = "Sexual Training"
        m["変態"] = "変態"
        m["淫乱"] = "Naughty / Lewd"
        m["淫亂"] = "Naughty / Lewd"
        m["naughty / lewd"] = "Naughty / Lewd"
        m["露出"] = "Outdoor Exposure"
        m["outdoor exposure"] = "Outdoor Exposure"
        m["言葉責め"] = "Verbal Humiliation"
        m["言语刺激"] = "Verbal Humiliation"
        m["言語刺激"] = "Verbal Humiliation"
        m["verbal humiliation"] = "Verbal Humiliation"
        m["青姦"] = "Outdoor Sex"
        m["野外/野战"] = "Outdoor Sex"
        m["野外/野戰"] = "Outdoor Sex"
        m["outdoor sex"] = "Outdoor Sex"
        m["拘束"] = "Restraint"
        m["restraint"] = "Restraint"
        m["奴隷"] = "Slave"
        m["奴隶"] = "Slave"
        m["奴隸"] = "Slave"
        m["slave"] = "Slave"
        m["浣腸"] = "Enema"
        m["灌肠"] = "Enema"
        m["灌腸"] = "Enema"
        m["enema"] = "Enema"
        m["羞恥/恥辱"] = "Shame / Humiliation"
        m["羞耻/耻辱"] = "Shame / Humiliation"
        m["shame / humiliation"] = "Shame / Humiliation"
        m["恥辱"] = "恥辱"
        m["監禁"] = "Captivity"
        m["监禁"] = "Captivity"
        m["captivity"] = "Captivity"
        m["焦らし"] = "Tease"
        m["挑逗/调情"] = "Tease"
        m["挑逗/調情"] = "Tease"
        m["tease"] = "Tease"
        m["くすぐり"] = "Tickling"
        m["挠痒痒"] = "Tickling"
        m["撓癢癢"] = "Tickling"
        m["tickling"] = "Tickling"
        m["鬼畜"] = "Fiendish / Brutal"
        m["fiendish / brutal"] = "Fiendish / Brutal"
        m["盗撮"] = "Upskirt / Spy Photo"
        m["偷拍/盗摄"] = "Upskirt / Spy Photo"
        m["偷拍/盜攝"] = "Upskirt / Spy Photo"
        m["upskirt / spy photo"] = "Upskirt / Spy Photo"
        m["男性受け"] = "Submissive Man"
        m["男性受"] = "Submissive Man"
        m["submissive man"] = "Submissive Man"
        m["催眠"] = "Hypnosis"
        m["hypnosis"] = "Hypnosis"
        m["百合"] = "Yuri / Girls Love"
        m["yuri / girls love"] = "Yuri / Girls Love"
        m["放尿/おしっこ"] = "Urination / Peeing"
        m["放尿/小便"] = "Urination / Peeing"
        m["urination / peeing"] = "Urination / Peeing"
        m["アナル"] = "Anal"
        m["肛交"] = "Anal"
        m["anal"] = "Anal"
        m["スカトロ"] = "Scatology"
        m["粪便/排泄物"] = "Scatology"
        m["糞便/排泄物"] = "Scatology"
        m["scatology"] = "Scatology"
        m["触手"] = "Tentacle"
        m["觸手"] = "Tentacle"
        m["tentacle"] = "Tentacle"
        m["獣姦"] = "Bestiality"
        m["兽奸"] = "Bestiality"
        m["獸姦"] = "Bestiality"
        m["bestiality"] = "Bestiality"
        m["機械姦"] = "Machine Sex"
        m["机械奸"] = "Machine Sex"
        m["機械奸"] = "Machine Sex"
        m["machine sex"] = "Machine Sex"
        m["拡張"] = "Stretch / Expansion"
        m["扩张"] = "Stretch / Expansion"
        m["擴張"] = "Stretch / Expansion"
        m["stretch / expansion"] = "Stretch / Expansion"
        m["ショートカット"] = "Short Hair"
        m["短发"] = "Short Hair"
        m["短髮"] = "Short Hair"
        m["short hair"] = "Short Hair"
        m["ロングヘア"] = "Long Hair"
        m["长发"] = "Long Hair"
        m["長髮"] = "Long Hair"
        m["long hair"] = "Long Hair"
        m["金髪"] = "Blonde Hair"
        m["金发"] = "Blonde Hair"
        m["金髮"] = "Blonde Hair"
        m["blonde hair"] = "Blonde Hair"
        m["黒髪"] = "Black Hair"
        m["黑发"] = "Black Hair"
        m["黑髮"] = "Black Hair"
        m["black hair"] = "Black Hair"
        m["ポニーテール"] = "Ponytail"
        m["单马尾"] = "Ponytail"
        m["單馬尾"] = "Ponytail"
        m["ponytail"] = "Ponytail"
        m["ツインテール"] = "Twin Tail"
        m["双马尾"] = "Twin Tail"
        m["雙馬尾"] = "Twin Tail"
        m["twin tail"] = "Twin Tail"
        m["ネコミミ"] = "Nekomimi (Cat Ears)"
        m["猫耳"] = "Nekomimi (Cat Ears)"
        m["貓耳"] = "Nekomimi (Cat Ears)"
        m["nekomimi (cat ears)"] = "Nekomimi (Cat Ears)"
        m["獣耳"] = "Animal Ears"
        m["兽耳"] = "Animal Ears"
        m["獸耳"] = "Animal Ears"
        m["animal ears"] = "Animal Ears"
        m["長身"] = "Tall Person"
        m["高挑"] = "Tall Person"
        m["tall person"] = "Tall Person"
        m["スレンダー"] = "Slender"
        m["苗条"] = "Slender"
        m["苗條"] = "Slender"
        m["slender"] = "Slender"
        m["ムチムチ"] = "Voluptuous / Plump"
        m["丰满"] = "Voluptuous / Plump"
        m["豐滿"] = "Voluptuous / Plump"
        m["voluptuous / plump"] = "Voluptuous / Plump"
        m["羽根"] = "羽根"
        m["筋肉"] = "Muscular"
        m["肌肉"] = "Muscular"
        m["muscular"] = "Muscular"
        m["巨乳/爆乳"] = "Big Breasts"
        m["big breasts"] = "Big Breasts"
        m["貧乳/微乳"] = "Tiny Breasts"
        m["贫乳/微乳"] = "Tiny Breasts"
        m["tiny breasts"] = "Tiny Breasts"
        m["複乳/怪乳/超乳"] = "Multi- / Monster- / Mega-breasts"
        m["复乳/怪乳/超乳"] = "Multi- / Monster- / Mega-breasts"
        m["復乳/怪乳/超乳"] = "Multi- / Monster- / Mega-breasts"
        m["multi- / monster- / mega-breasts"] = "Multi- / Monster- / Mega-breasts"
        m["乳首/乳輪"] = "Nipples / Areola"
        m["乳头/乳晕"] = "Nipples / Areola"
        m["乳頭/乳暈"] = "Nipples / Areola"
        m["nipples / areola"] = "Nipples / Areola"
        m["ぼて腹/妊婦"] = "Pregnant Woman"
        m["西瓜肚/孕妇"] = "Pregnant Woman"
        m["西瓜肚/孕婦"] = "Pregnant Woman"
        m["pregnant woman"] = "Pregnant Woman"
        m["ツルペタ"] = "Tsurupeta"
        m["平胸/飞机场"] = "Tsurupeta"
        m["平胸/飛機場"] = "Tsurupeta"
        m["tsurupeta"] = "Tsurupeta"
        m["パイパン"] = "No Pubic Hair"
        m["白虎/无阴毛"] = "No Pubic Hair"
        m["白虎/無陰毛"] = "No Pubic Hair"
        m["no pubic hair"] = "No Pubic Hair"
        m["陰毛/腋毛"] = "Pubic Hair / Armpit Hair"
        m["阴毛/腋毛"] = "Pubic Hair / Armpit Hair"
        m["pubic hair / armpit hair"] = "Pubic Hair / Armpit Hair"
        m["フタナリ"] = "Futanari / Hermaphrodite"
        m["扶她"] = "Futanari / Hermaphrodite"
        m["futanari / hermaphrodite"] = "Futanari / Hermaphrodite"
        m["巨根"] = "Large Cock"
        m["large cock"] = "Large Cock"
        m["童貞"] = "Virgin Male"
        m["童贞/处男"] = "Virgin Male"
        m["童貞/處男"] = "Virgin Male"
        m["virgin male"] = "Virgin Male"
        m["処女"] = "Virgin Female"
        m["处女"] = "Virgin Female"
        m["處女"] = "Virgin Female"
        m["virgin female"] = "Virgin Female"
        m["巨大化"] = "Supersize"
        m["supersize"] = "Supersize"
        m["しっぽ"] = "しっぽ"
        m["方言"] = "Dialect (Language)"
        m["dialect (language)"] = "Dialect (Language)"
        m["ボクっ娘"] = "Boyish Girl"
        m["男性自称少女/仆娘"] = "Boyish Girl"
        m["男性自稱少女/僕娘"] = "Boyish Girl"
        m["boyish girl"] = "Boyish Girl"
        m["無表情"] = "Expressionless / Deadpan"
        m["无表情"] = "Expressionless / Deadpan"
        m["expressionless / deadpan"] = "Expressionless / Deadpan"
        m["猟奇"] = "Bizarre / Eccentric"
        m["猎奇"] = "Bizarre / Eccentric"
        m["獵奇"] = "Bizarre / Eccentric"
        m["bizarre / eccentric"] = "Bizarre / Eccentric"
        m["人体改造"] = "Body Modification"
        m["人體改造"] = "Body Modification"
        m["body modification"] = "Body Modification"
        m["拷問"] = "Torture"
        m["拷问"] = "Torture"
        m["torture"] = "Torture"
        m["フィストファック"] = "Fisting / Fist Sex"
        m["拳交"] = "Fisting / Fist Sex"
        m["fisting / fist sex"] = "Fisting / Fist Sex"
        m["ニプルファック"] = "Nipple Penetration"
        m["乳头交"] = "Nipple Penetration"
        m["乳頭交"] = "Nipple Penetration"
        m["nipple penetration"] = "Nipple Penetration"
        m["血液/流血"] = "Blood / Bleeding"
        m["blood / bleeding"] = "Blood / Bleeding"
        m["狂気"] = "Madness"
        m["疯狂"] = "Madness"
        m["瘋狂"] = "Madness"
        m["madness"] = "Madness"
        m["少女"] = "Girl"
        m["girl"] = "Girl"
        m["ロリ"] = "Loli"
        m["萝莉"] = "Loli"
        m["蘿莉"] = "Loli"
        m["loli"] = "Loli"
        m["ぷに"] = "Puni"
        m["娃娃脸/婴儿肥"] = "Puni"
        m["娃娃臉/嬰兒肥"] = "Puni"
        m["puni"] = "Puni"
        m["年上"] = "Senior"
        m["senior"] = "Senior"
        m["少年"] = "Boy"
        m["boy"] = "Boy"
        m["ショタ"] = "Shota"
        m["正太"] = "Shota"
        m["shota"] = "Shota"
        m["妹"] = "Younger Sister"
        m["妹妹"] = "Younger Sister"
        m["younger sister"] = "Younger Sister"
        m["母親"] = "Mother"
        m["母亲"] = "Mother"
        m["mother"] = "Mother"
        m["義妹"] = "Younger Stepsister"
        m["义妹"] = "Younger Stepsister"
        m["younger stepsister"] = "Younger Stepsister"
        m["娘"] = "Daughter"
        m["女儿"] = "Daughter"
        m["女兒"] = "Daughter"
        m["daughter"] = "Daughter"
        m["義母"] = "Stepmother"
        m["义母"] = "Stepmother"
        m["stepmother"] = "Stepmother"
        m["義姉"] = "Older Stepsister"
        m["义姐"] = "Older Stepsister"
        m["義姐"] = "Older Stepsister"
        m["older stepsister"] = "Older Stepsister"
        m["熟女"] = "Mature Woman / MILF"
        m["mature woman / milf"] = "Mature Woman / MILF"
        m["人妻"] = "Married Woman"
        m["married woman"] = "Married Woman"
        m["お姉さん"] = "Oneesan / Older Girl / Older Sister"
        m["姐姐"] = "Oneesan / Older Girl / Older Sister"
        m["oneesan / older girl / older sister"] = "Oneesan / Older Girl / Older Sister"
        m["既婚者"] = "Married Person"
        m["已婚者"] = "Married Person"
        m["married person"] = "Married Person"
        m["幼なじみ"] = "Childhood Friend"
        m["青梅竹马"] = "Childhood Friend"
        m["青梅竹馬"] = "Childhood Friend"
        m["childhood friend"] = "Childhood Friend"
        m["双子"] = "Twins"
        m["双胞胎"] = "Twins"
        m["雙胞胎"] = "Twins"
        m["twins"] = "Twins"
        m["保健医"] = "School Nurse"
        m["保健医生/校医"] = "School Nurse"
        m["保健醫生/校醫"] = "School Nurse"
        m["school nurse"] = "School Nurse"
        m["女医"] = "Female Doctor"
        m["女医生"] = "Female Doctor"
        m["女醫生"] = "Female Doctor"
        m["female doctor"] = "Female Doctor"
        m["女教師"] = "Female Teacher"
        m["女教师"] = "Female Teacher"
        m["female teacher"] = "Female Teacher"
        m["教師"] = "Teacher"
        m["教师"] = "Teacher"
        m["teacher"] = "Teacher"
        m["先輩"] = "先輩"
        m["サラリーマン"] = "Salaried Worker"
        m["白领/上班族"] = "Salaried Worker"
        m["白領/上班族"] = "Salaried Worker"
        m["salaried worker"] = "Salaried Worker"
        m["ホスト"] = "Host"
        m["牛郎"] = "Host"
        m["host"] = "Host"
        m["ol"] = "Office Lady"
        m["office lady"] = "Office Lady"
        m["戦士"] = "Warrior"
        m["战士"] = "Warrior"
        m["戰士"] = "Warrior"
        m["warrior"] = "Warrior"
        m["女王様/お姫様"] = "Queen / Princess"
        m["女王/公主"] = "Queen / Princess"
        m["queen / princess"] = "Queen / Princess"
        m["エルフ/妖精"] = "Elf / Fairy"
        m["精灵/妖精"] = "Elf / Fairy"
        m["精靈/妖精"] = "Elf / Fairy"
        m["elf / fairy"] = "Elf / Fairy"
        m["天使/悪魔"] = "Angel / Demon"
        m["天使/恶魔"] = "Angel / Demon"
        m["天使/惡魔"] = "Angel / Demon"
        m["angel / demon"] = "Angel / Demon"
        m["同性愛者"] = "同性愛者"
        m["幽霊"] = "Ghost"
        m["幽灵"] = "Ghost"
        m["幽靈"] = "Ghost"
        m["ghost"] = "Ghost"
        m["魔法少女"] = "Magical Girl"
        m["magical girl"] = "Magical Girl"
        m["魔法使い/魔女"] = "Magician / Witch"
        m["魔法师/魔女"] = "Magician / Witch"
        m["魔法師/魔女"] = "Magician / Witch"
        m["magician / witch"] = "Magician / Witch"
        m["お嬢様"] = "Upper-class Girl"
        m["大小姐"] = "Upper-class Girl"
        m["upper-class girl"] = "Upper-class Girl"
        m["妖怪"] = "Youkai"
        m["youkai"] = "Youkai"
        m["ニューハーフ"] = "Shemale"
        m["人妖"] = "Shemale"
        m["shemale"] = "Shemale"
        m["性転換(ts)"] = "Sex Change / Transsexual"
        m["性转换(ts)"] = "Sex Change / Transsexual"
        m["性轉換(ts)"] = "Sex Change / Transsexual"
        m["sex change / transsexual"] = "Sex Change / Transsexual"
        m["天然"] = "Natural Airhead"
        m["天然呆"] = "Natural Airhead"
        m["natural airhead"] = "Natural Airhead"
        m["電波"] = "電波"
        m["インテリ"] = "Intellectual"
        m["知识分子"] = "Intellectual"
        m["知識分子"] = "Intellectual"
        m["intellectual"] = "Intellectual"
        m["擬人化"] = "Personification"
        m["拟人化"] = "Personification"
        m["personification"] = "Personification"
        m["女体化"] = "Feminization"
        m["女體化"] = "Feminization"
        m["feminization"] = "Feminization"
        m["けもの/獣化"] = "Kemo / Animalization / Transfur"
        m["野兽/兽化"] = "Kemo / Animalization / Transfur"
        m["野獸/獸化"] = "Kemo / Animalization / Transfur"
        m["kemo / animalization / transfur"] = "Kemo / Animalization / Transfur"
        m["ロボット/アンドロイド"] = "Robot / Android"
        m["机器人/仿生人"] = "Robot / Android"
        m["機器人/仿生人"] = "Robot / Android"
        m["robot / android"] = "Robot / Android"
        m["メガネ"] = "Glasses"
        m["眼镜"] = "Glasses"
        m["眼鏡"] = "Glasses"
        m["glasses"] = "Glasses"
        m["首輪/鎖/拘束具"] = "Collar / Chain / Restraints"
        m["项圈/锁链/拘束道具"] = "Collar / Chain / Restraints"
        m["項圈/鎖鏈/拘束道具"] = "Collar / Chain / Restraints"
        m["collar / chain / restraints"] = "Collar / Chain / Restraints"
        m["道具/異物"] = "Foreign Objects"
        m["道具/异物"] = "Foreign Objects"
        m["foreign objects"] = "Foreign Objects"
        m["靴下"] = "Socks"
        m["袜子"] = "Socks"
        m["襪子"] = "Socks"
        m["socks"] = "Socks"
        m["ピアス/装飾品"] = "Piercings / Accessories"
        m["耳环/装饰品"] = "Piercings / Accessories"
        m["耳環/裝飾品"] = "Piercings / Accessories"
        m["piercings / accessories"] = "Piercings / Accessories"
        m["ムチ/縄/蝋燭"] = "Whip / Rope / Candle"
        m["鞭子/绳子/蜡烛"] = "Whip / Rope / Candle"
        m["鞭子/繩子/蠟燭"] = "Whip / Rope / Candle"
        m["whip / rope / candle"] = "Whip / Rope / Candle"
        m["おもちゃ"] = "Toys"
        m["玩具"] = "Toys"
        m["toys"] = "Toys"
        m["薬物"] = "Drugs"
        m["药物"] = "Drugs"
        m["藥物"] = "Drugs"
        m["drugs"] = "Drugs"
        m["ローション"] = "Lotion"
        m["润滑液"] = "Lotion"
        m["潤滑液"] = "Lotion"
        m["lotion"] = "Lotion"
        m["姉妹"] = "Sisters"
        m["姐妹"] = "Sisters"
        m["sisters"] = "Sisters"
        m["変身ヒロイン"] = "Transforming Girl"
        m["变身女主"] = "Transforming Girl"
        m["變身女主"] = "Transforming Girl"
        m["transforming girl"] = "Transforming Girl"
        m["下克上"] = "Gekokujo (the lower rules the higher)"
        m["gekokujo (the lower rules the higher)"] = "Gekokujo (the lower rules the higher)"
        m["リバ"] = "Reversible"
        m["攻受互换"] = "Reversible"
        m["攻受互換"] = "Reversible"
        m["reversible"] = "Reversible"
    }

    private fun addNamePart3(m: MutableMap<String, String>) {
        m["ヤクザ/裏社会"] = "Crime / Gangster"
        m["黑社会/黑手党"] = "Crime / Gangster"
        m["黑社會/黑手黨"] = "Crime / Gangster"
        m["crime / gangster"] = "Crime / Gangster"
        m["兄"] = "Older Brother"
        m["哥哥"] = "Older Brother"
        m["older brother"] = "Older Brother"
        m["弟"] = "Younger Brother"
        m["弟弟"] = "Younger Brother"
        m["younger brother"] = "Younger Brother"
        m["父"] = "Father"
        m["父亲"] = "Father"
        m["父親"] = "Father"
        m["father"] = "Father"
        m["健気受け"] = "Diligent (Submissive)"
        m["健气受"] = "Diligent (Submissive)"
        m["健氣受"] = "Diligent (Submissive)"
        m["diligent (submissive)"] = "Diligent (Submissive)"
        m["年下攻め"] = "Younger (Dominant)"
        m["younger (dominant)"] = "Younger (Dominant)"
        m["同級生/同僚"] = "Classmate / Colleague"
        m["同学/同事"] = "Classmate / Colleague"
        m["同學/同事"] = "Classmate / Colleague"
        m["classmate / colleague"] = "Classmate / Colleague"
        m["強気受け"] = "Strong Willed (Submissive)"
        m["强气受"] = "Strong Willed (Submissive)"
        m["強氣受"] = "Strong Willed (Submissive)"
        m["strong willed (submissive)"] = "Strong Willed (Submissive)"
        m["俺様攻め"] = "Lordly Manner (Dominant)"
        m["帝王攻"] = "Lordly Manner (Dominant)"
        m["lordly manner (dominant)"] = "Lordly Manner (Dominant)"
        m["警察/刑事"] = "Police / Detective"
        m["警察/刑警"] = "Police / Detective"
        m["police / detective"] = "Police / Detective"
        m["先輩/後輩"] = "Junior / Senior (at work, school, etc)"
        m["前辈/后辈"] = "Junior / Senior (at work, school, etc)"
        m["前輩/後輩"] = "Junior / Senior (at work, school, etc)"
        m["junior / senior (at work, school, etc)"] = "Junior / Senior (at work, school, etc)"
        m["やんちゃ受け"] = "Mischievous (Submissive)"
        m["调皮受"] = "Mischievous (Submissive)"
        m["調皮受"] = "Mischievous (Submissive)"
        m["mischievous (submissive)"] = "Mischievous (Submissive)"
        m["ヘタレ攻め"] = "Weak Willed (Dominant)"
        m["废柴攻"] = "Weak Willed (Dominant)"
        m["廢柴攻"] = "Weak Willed (Dominant)"
        m["weak willed (dominant)"] = "Weak Willed (Dominant)"
        m["主従"] = "Master and Servant"
        m["主从/主仆"] = "Master and Servant"
        m["主從/主僕"] = "Master and Servant"
        m["master and servant"] = "Master and Servant"
        m["誘い受け"] = "Seductive (Submissive)"
        m["诱受"] = "Seductive (Submissive)"
        m["誘受"] = "Seductive (Submissive)"
        m["seductive (submissive)"] = "Seductive (Submissive)"
        m["クール攻め"] = "Cool Attitude (Dominant)"
        m["高冷攻"] = "Cool Attitude (Dominant)"
        m["cool attitude (dominant)"] = "Cool Attitude (Dominant)"
        m["オヤジ受け"] = "Middle Aged (Submissive)"
        m["大叔受"] = "Middle Aged (Submissive)"
        m["middle aged (submissive)"] = "Middle Aged (Submissive)"
        m["クール受け"] = "Cool Attitude (Submissive)"
        m["高冷受"] = "Cool Attitude (Submissive)"
        m["cool attitude (submissive)"] = "Cool Attitude (Submissive)"
        m["執事"] = "Butler"
        m["管家/执事"] = "Butler"
        m["管家/執事"] = "Butler"
        m["butler"] = "Butler"
        m["ソフトエッチ"] = "Softcore Eroticism"
        m["软色情"] = "Softcore Eroticism"
        m["軟色情"] = "Softcore Eroticism"
        m["softcore eroticism"] = "Softcore Eroticism"
        m["シリーズもの"] = "Serial Product"
        m["系列作品"] = "Serial Product"
        m["serial product"] = "Serial Product"
        m["ミステリー"] = "Mystery"
        m["推理"] = "Mystery"
        m["mystery"] = "Mystery"
        m["おむつ"] = "Diaper"
        m["尿布/尿不湿"] = "Diaper"
        m["尿布/尿不溼"] = "Diaper"
        m["diaper"] = "Diaper"
        m["丸呑み"] = "Vore"
        m["丸吞"] = "Vore"
        m["vore"] = "Vore"
        m["電車"] = "Train"
        m["电车"] = "Train"
        m["train"] = "Train"
        m["寝取り"] = "Cuckoldry (Netori)"
        m["ntr(黄毛视角)"] = "Cuckoldry (Netori)"
        m["ntr(黃毛視角)"] = "Cuckoldry (Netori)"
        m["cuckoldry (netori)"] = "Cuckoldry (Netori)"
        m["男の娘"] = "Otoko no ko"
        m["伪娘"] = "Otoko no ko"
        m["僞娘"] = "Otoko no ko"
        m["otoko no ko"] = "Otoko no ko"
        m["おやじ"] = "大叔"
        m["大叔"] = "大叔"
        m["あまあま"] = "あまあま"
        m["無理矢理"] = "無理矢理"
        m["料理/グルメ"] = "Cooking / Gourmet"
        m["料理/美食"] = "Cooking / Gourmet"
        m["cooking / gourmet"] = "Cooking / Gourmet"
        m["アンソロジー"] = "Anthology"
        m["选集"] = "Anthology"
        m["選集"] = "Anthology"
        m["anthology"] = "Anthology"
        m["評論"] = "Critical Essay"
        m["评论"] = "Critical Essay"
        m["critical essay"] = "Critical Essay"
        m["おさわり"] = "Touch / Feel"
        m["触摸/抚摸"] = "Touch / Feel"
        m["觸摸/撫摸"] = "Touch / Feel"
        m["touch / feel"] = "Touch / Feel"
        m["きせかえ"] = "Clothes Changing / Dress up"
        m["换装"] = "Clothes Changing / Dress up"
        m["換裝"] = "Clothes Changing / Dress up"
        m["clothes changing / dress up"] = "Clothes Changing / Dress up"
        m["リョナ"] = "Ryona / Brutal"
        m["虐待/ryona"] = "Ryona / Brutal"
        m["ryona / brutal"] = "Ryona / Brutal"
        m["催眠音声"] = "Hypnotic Voice"
        m["催眠音聲"] = "Hypnotic Voice"
        m["hypnotic voice"] = "Hypnotic Voice"
        m["実姉"] = "Real Elder Sister"
        m["亲姐姐"] = "Real Elder Sister"
        m["親姐姐"] = "Real Elder Sister"
        m["real elder sister"] = "Real Elder Sister"
        m["ヤンデレ"] = "Yandere"
        m["病娇"] = "Yandere"
        m["病嬌"] = "Yandere"
        m["yandere"] = "Yandere"
        m["人外娘/モンスター娘"] = "Nonhuman / Monster Girl"
        m["人外娘/魔物娘"] = "Nonhuman / Monster Girl"
        m["nonhuman / monster girl"] = "Nonhuman / Monster Girl"
        m["社長"] = "Company President"
        m["社长"] = "Company President"
        m["company president"] = "Company President"
        m["医者"] = "Doctor"
        m["医生"] = "Doctor"
        m["醫生"] = "Doctor"
        m["doctor"] = "Doctor"
        m["褐色/日焼け"] = "Tanned Skin / Suntan"
        m["褐皮/晒痕"] = "Tanned Skin / Suntan"
        m["褐皮/曬痕"] = "Tanned Skin / Suntan"
        m["tanned skin / suntan"] = "Tanned Skin / Suntan"
        m["包茎"] = "Phimosis"
        m["包莖"] = "Phimosis"
        m["phimosis"] = "Phimosis"
        m["アヘ顔"] = "Ahegao / Gapeface"
        m["高潮脸/阿黑颜"] = "Ahegao / Gapeface"
        m["高潮臉/阿黑顏"] = "Ahegao / Gapeface"
        m["ahegao / gapeface"] = "Ahegao / Gapeface"
        m["異種姦"] = "Interspecies Sex"
        m["异种奸"] = "Interspecies Sex"
        m["異種奸"] = "Interspecies Sex"
        m["interspecies sex"] = "Interspecies Sex"
        m["悪堕ち"] = "Corrupted Morals"
        m["恶堕"] = "Corrupted Morals"
        m["惡墮"] = "Corrupted Morals"
        m["corrupted morals"] = "Corrupted Morals"
        m["洗脳"] = "Brainwashing"
        m["洗脑"] = "Brainwashing"
        m["洗腦"] = "Brainwashing"
        m["brainwashing"] = "Brainwashing"
        m["青年"] = "Seinen"
        m["seinen"] = "Seinen"
        m["学生"] = "Student"
        m["學生"] = "Student"
        m["student"] = "Student"
        m["ガテン系"] = "Blue-collar Worker"
        m["蓝领/工人"] = "Blue-collar Worker"
        m["藍領/工人"] = "Blue-collar Worker"
        m["blue-collar worker"] = "Blue-collar Worker"
        m["レスラー/格闘家"] = "Wrestler / Fighter"
        m["摔角手/格斗家"] = "Wrestler / Fighter"
        m["摔角手/格鬥家"] = "Wrestler / Fighter"
        m["wrestler / fighter"] = "Wrestler / Fighter"
        m["芸能人/アイドル/モデル"] = "Entertainer / Idol / Model"
        m["艺人/偶像/模特"] = "Entertainer / Idol / Model"
        m["藝人/偶像/模特"] = "Entertainer / Idol / Model"
        m["entertainer / idol / model"] = "Entertainer / Idol / Model"
        m["体育会系/スポーツ選手"] = "Jock / Athlete / Sports"
        m["体育系/运动员"] = "Jock / Athlete / Sports"
        m["體育系/運動員"] = "Jock / Athlete / Sports"
        m["jock / athlete / sports"] = "Jock / Athlete / Sports"
        m["外国人"] = "Foreigner"
        m["外國人"] = "Foreigner"
        m["foreigner"] = "Foreigner"
        m["ヤリチン/プレイボーイ"] = "Playboy"
        m["海王/花花公子"] = "Playboy"
        m["playboy"] = "Playboy"
        m["ゾンビ"] = "Zombie"
        m["僵尸/丧尸"] = "Zombie"
        m["殭屍/喪屍"] = "Zombie"
        m["zombie"] = "Zombie"
        m["ギャル"] = "Gal"
        m["辣妹"] = "Gal"
        m["gal"] = "Gal"
        m["ビッチ"] = "Bitch / Slut"
        m["婊子"] = "Bitch / Slut"
        m["bitch / slut"] = "Bitch / Slut"
        m["不良/ヤンキー"] = "Delinquent / Hoodlum"
        m["不良/混混"] = "Delinquent / Hoodlum"
        m["delinquent / hoodlum"] = "Delinquent / Hoodlum"
        m["逆ハーレム"] = "Reverse Harem"
        m["逆后宫"] = "Reverse Harem"
        m["逆後宮"] = "Reverse Harem"
        m["reverse harem"] = "Reverse Harem"
        m["俺様"] = "Egocentric"
        m["高傲男"] = "Egocentric"
        m["egocentric"] = "Egocentric"
        m["叔父/義父"] = "Uncle / Stepfather"
        m["叔父/义父"] = "Uncle / Stepfather"
        m["uncle / stepfather"] = "Uncle / Stepfather"
        m["上司"] = "Boss"
        m["boss"] = "Boss"
        m["アラブ"] = "Arab"
        m["阿拉伯"] = "Arab"
        m["arab"] = "Arab"
        m["男子妊娠/出産"] = "Male Pregnancy / Delivery"
        m["男子怀孕/分娩"] = "Male Pregnancy / Delivery"
        m["男子懷孕/分娩"] = "Male Pregnancy / Delivery"
        m["male pregnancy / delivery"] = "Male Pregnancy / Delivery"
        m["王子様/王子系"] = "Prince / Royalty"
        m["王子殿下/王子系"] = "Prince / Royalty"
        m["prince / royalty"] = "Prince / Royalty"
        m["女主人公"] = "Female Protagonist"
        m["female protagonist"] = "Female Protagonist"
        m["逆転無し"] = "No Reverse"
        m["无逆转"] = "No Reverse"
        m["無逆轉"] = "No Reverse"
        m["no reverse"] = "No Reverse"
        m["男無"] = "男無"
        m["出会い"] = "出会い"
        m["出會い"] = "出会い"
        m["初体験"] = "First Experience"
        m["初体验"] = "First Experience"
        m["初體驗"] = "First Experience"
        m["first experience"] = "First Experience"
        m["同棲"] = "Cohabitation"
        m["婚前同居"] = "Cohabitation"
        m["cohabitation"] = "Cohabitation"
        m["浮気"] = "Cheating / Adultery"
        m["出轨"] = "Cheating / Adultery"
        m["出軌"] = "Cheating / Adultery"
        m["cheating / adultery"] = "Cheating / Adultery"
        m["ノンフィクション/体験談"] = "Non-fiction / Real Story"
        m["非虚构/纪实"] = "Non-fiction / Real Story"
        m["非虛構/紀實"] = "Non-fiction / Real Story"
        m["non-fiction / real story"] = "Non-fiction / Real Story"
        m["耳かき"] = "Ear Cleaning"
        m["掏耳"] = "Ear Cleaning"
        m["ear cleaning"] = "Ear Cleaning"
        m["憑依"] = "Possession"
        m["附身"] = "Possession"
        m["possession"] = "Possession"
        m["時間停止"] = "Time Stopping"
        m["时间停止"] = "Time Stopping"
        m["time stopping"] = "Time Stopping"
        m["石化"] = "Petrifaction"
        m["petrifaction"] = "Petrifaction"
        m["売春/援交"] = "Prostitution / Paid Dating"
        m["卖春/援交"] = "Prostitution / Paid Dating"
        m["賣春/援交"] = "Prostitution / Paid Dating"
        m["prostitution / paid dating"] = "Prostitution / Paid Dating"
        m["風俗/ソープ"] = "Sex Industry / Soapland"
        m["风俗/泡泡浴"] = "Sex Industry / Soapland"
        m["風俗/泡泡浴"] = "Sex Industry / Soapland"
        m["sex industry / soapland"] = "Sex Industry / Soapland"
        m["色仕掛け"] = "Coquettish / Seduction"
        m["色诱"] = "Coquettish / Seduction"
        m["色誘"] = "Coquettish / Seduction"
        m["coquettish / seduction"] = "Coquettish / Seduction"
        m["少年コミック"] = "Shonen Manga"
        m["少年漫画"] = "Shonen Manga"
        m["少年漫畫"] = "Shonen Manga"
        m["shonen manga"] = "Shonen Manga"
        m["少女コミック"] = "Shojo Manga"
        m["少女漫画"] = "Shojo Manga"
        m["少女漫畫"] = "Shojo Manga"
        m["shojo manga"] = "Shojo Manga"
        m["青年コミック"] = "Seinen Manga"
        m["青年漫画"] = "Seinen Manga"
        m["青年漫畫"] = "Seinen Manga"
        m["seinen manga"] = "Seinen Manga"
        m["女性コミック"] = "Josei Manga"
        m["女性漫画"] = "Josei Manga"
        m["女性漫畫"] = "Josei Manga"
        m["josei manga"] = "Josei Manga"
        m["動物/ペット"] = "Animal / Pet"
        m["动物/宠物"] = "Animal / Pet"
        m["動物/寵物"] = "Animal / Pet"
        m["animal / pet"] = "Animal / Pet"
        m["ラブコメ"] = "Love Comedy / Romcom"
        m["爱情喜剧"] = "Love Comedy / Romcom"
        m["愛情喜劇"] = "Love Comedy / Romcom"
        m["love comedy / romcom"] = "Love Comedy / Romcom"
        m["尿道"] = "Urethra"
        m["urethra"] = "Urethra"
        m["ノンケ"] = "Heterosexual / Nonke"
        m["直男/直女"] = "Heterosexual / Nonke"
        m["heterosexual / nonke"] = "Heterosexual / Nonke"
        m["バイ"] = "Bisexual"
        m["双性恋"] = "Bisexual"
        m["雙性戀"] = "Bisexual"
        m["bisexual"] = "Bisexual"
        m["スパンキング"] = "Spanking"
        m["打屁股"] = "Spanking"
        m["spanking"] = "Spanking"
        m["モブ姦"] = "Mob Sex"
        m["路人奸"] = "Mob Sex"
        m["mob sex"] = "Mob Sex"
        m["ガチムチ"] = "Stout and Sturdy"
        m["健壮"] = "Stout and Sturdy"
        m["健壯"] = "Stout and Sturdy"
        m["stout and sturdy"] = "Stout and Sturdy"
        m["太め/デブ"] = "Chubby / Fat"
        m["微胖/肥胖"] = "Chubby / Fat"
        m["chubby / fat"] = "Chubby / Fat"
        m["短髪"] = "Short Hair (Male)"
        m["short hair (male)"] = "Short Hair (Male)"
        m["腹パン"] = "Gut Punch"
        m["腹击"] = "Gut Punch"
        m["腹擊"] = "Gut Punch"
        m["gut punch"] = "Gut Punch"
        m["未亡人"] = "Widow"
        m["寡妇"] = "Widow"
        m["寡婦"] = "Widow"
        m["widow"] = "Widow"
        m["イラマチオ"] = "Irrumatio"
        m["深喉口交(男主导)"] = "Irrumatio"
        m["深喉口交(男主導)"] = "Irrumatio"
        m["irrumatio"] = "Irrumatio"
        m["口内射精"] = "Oral Cumshot"
        m["口内射精/口爆"] = "Oral Cumshot"
        m["口內射精/口爆"] = "Oral Cumshot"
        m["oral cumshot"] = "Oral Cumshot"
        m["ごっくん/食ザー"] = "Cum Swallowing"
        m["吞精/食精"] = "Cum Swallowing"
        m["cum swallowing"] = "Cum Swallowing"
        m["蟲姦"] = "Insect Sex"
        m["虫奸"] = "Insect Sex"
        m["蟲奸"] = "Insect Sex"
        m["insect sex"] = "Insect Sex"
        m["女性向"] = "女性向"
        m["オメガバース"] = "Omegaverse"
        m["abo世界观"] = "Omegaverse"
        m["abo世界觀"] = "Omegaverse"
        m["omegaverse"] = "Omegaverse"
        m["ロマンス"] = "Romance"
        m["浪漫"] = "Romance"
        m["romance"] = "Romance"
        m["睡眠姦"] = "Sleep Sex"
        m["睡眠奸"] = "Sleep Sex"
        m["sleep sex"] = "Sleep Sex"
        m["バイノーラル/ダミヘ"] = "Binaural"
        m["双声道立体声/人头麦"] = "Binaural"
        m["雙聲道立體聲/人頭麥"] = "Binaural"
        m["binaural"] = "Binaural"
        m["asmr"] = "ASMR"
        m["クンニ"] = "Cunnilingus"
        m["舔阴"] = "Cunnilingus"
        m["舔陰"] = "Cunnilingus"
        m["cunnilingus"] = "Cunnilingus"
        m["耳舐め"] = "Ear Licking"
        m["舔耳"] = "Ear Licking"
        m["ear licking"] = "Ear Licking"
        m["潮吹き"] = "Squirting / Gushing"
        m["潮吹"] = "Squirting / Gushing"
        m["squirting / gushing"] = "Squirting / Gushing"
        m["男主人公"] = "Male Protagonist"
        m["male protagonist"] = "Male Protagonist"
        m["ささやき"] = "Whispering"
        m["低语"] = "Whispering"
        m["低語"] = "Whispering"
        m["whispering"] = "Whispering"
        m["おねショタ"] = "Elder Girl x Younger Boy"
        m["姐姐×正太"] = "Elder Girl x Younger Boy"
        m["elder girl x younger boy"] = "Elder Girl x Younger Boy"
        m["くノ一"] = "Kunoichi (Ninja Girl)"
        m["女忍者"] = "Kunoichi (Ninja Girl)"
        m["kunoichi (ninja girl)"] = "Kunoichi (Ninja Girl)"
        m["サキュバス/淫魔"] = "Succubus / Incubus"
        m["魅魔/淫魔"] = "Succubus / Incubus"
        m["succubus / incubus"] = "Succubus / Incubus"
        m["技術書"] = "Technical Book"
        m["技术书"] = "Technical Book"
        m["technical book"] = "Technical Book"
        m["trpg"] = "TRPG"
        m["3d作品"] = "3D Works"
        m["3d works"] = "3D Works"
        m["ツクール"] = "RPG Maker"
        m["rpg制作大师"] = "RPG Maker"
        m["rpg製作大師"] = "RPG Maker"
        m["rpg maker"] = "RPG Maker"
        m["東方project"] = "Touhou Project"
        m["东方project"] = "Touhou Project"
        m["touhou project"] = "Touhou Project"
        m["vtuber"] = "VTuber"
        m["オナサポ"] = "Guided Masturbation"
        m["自慰辅助"] = "Guided Masturbation"
        m["自慰輔助"] = "Guided Masturbation"
        m["guided masturbation"] = "Guided Masturbation"
        m["総集編"] = "Compilation"
        m["总集篇"] = "Compilation"
        m["總集篇"] = "Compilation"
        m["compilation"] = "Compilation"
        m["trpgシナリオ"] = "TRPGシナリオ"
        m["異世界転生"] = "Isekai"
        m["异世界转生"] = "Isekai"
        m["異世界轉生"] = "Isekai"
        m["isekai"] = "Isekai"
        m["悪役令嬢"] = "Villainess"
        m["反派千金"] = "Villainess"
        m["villainess"] = "Villainess"
        m["執着攻め"] = "Clingy (Dominant)"
        m["执着攻"] = "Clingy (Dominant)"
        m["執着攻"] = "Clingy (Dominant)"
        m["clingy (dominant)"] = "Clingy (Dominant)"
        m["メス堕ち"] = "Fem-corruption"
        m["雌堕"] = "Fem-corruption"
        m["雌墮"] = "Fem-corruption"
        m["fem-corruption"] = "Fem-corruption"
        m["乳首責め"] = "Nipple Teasing"
        m["乳头刺激"] = "Nipple Teasing"
        m["乳頭刺激"] = "Nipple Teasing"
        m["nipple teasing"] = "Nipple Teasing"
        m["オホ声"] = "Vulgar Moans"
        m["哦吼淫叫"] = "Vulgar Moans"
        m["vulgar moans"] = "Vulgar Moans"
        m["メスガキ"] = "Mesugaki"
        m["雌小鬼"] = "Mesugaki"
        m["mesugaki"] = "Mesugaki"
        m["快楽堕ち"] = "Pleasure Corruption"
        m["沉迷快乐/快乐堕落"] = "Pleasure Corruption"
        m["沉迷快樂/快樂墮落"] = "Pleasure Corruption"
        m["pleasure corruption"] = "Pleasure Corruption"
        m["クリ責め"] = "Clit Teasing"
        m["阴蒂刺激"] = "Clit Teasing"
        m["陰蒂刺激"] = "Clit Teasing"
        m["clit teasing"] = "Clit Teasing"
        m["本番なし"] = "No Penetrative Sex"
        m["无插入/无正戏"] = "No Penetrative Sex"
        m["無插入/無正戲"] = "No Penetrative Sex"
        m["no penetrative sex"] = "No Penetrative Sex"
        m["寝取らせ"] = "Cuckoldry (Netorase)"
        m["故意被ntr/绿奴"] = "Cuckoldry (Netorase)"
        m["故意被ntr/綠奴"] = "Cuckoldry (Netorase)"
        m["cuckoldry (netorase)"] = "Cuckoldry (Netorase)"
        m["逆ntr"] = "Reverse Cuckoldry"
        m["reverse cuckoldry"] = "Reverse Cuckoldry"
        m["ロリババア"] = "Lolibaba"
        m["萝莉老太婆"] = "Lolibaba"
        m["蘿莉老太婆"] = "Lolibaba"
        m["lolibaba"] = "Lolibaba"
        m["逆アナル"] = "Reverse Anal"
        m["逆肛交"] = "Reverse Anal"
        m["reverse anal"] = "Reverse Anal"
        m["戦闘エロ"] = "Battle Fuck"
        m["战斗h"] = "Battle Fuck"
        m["戰鬥h"] = "Battle Fuck"
        m["battle fuck"] = "Battle Fuck"
        m["ショタおね"] = "Younger Boy x Elder Girl"
        m["正太×姐姐"] = "Younger Boy x Elder Girl"
        m["younger boy x elder girl"] = "Younger Boy x Elder Girl"
        m["女性優位"] = "Femdom"
        m["女性主导"] = "Femdom"
        m["女性主導"] = "Femdom"
        m["femdom"] = "Femdom"
        m["雄っぱい"] = "Pectorals / Man Boobs"
        m["男性胸部"] = "Pectorals / Man Boobs"
        m["pectorals / man boobs"] = "Pectorals / Man Boobs"
        m["ママ"] = "Mommie"
        m["妈妈"] = "Mommie"
        m["媽媽"] = "Mommie"
        m["mommie"] = "Mommie"
        m["体格差"] = "Body Size Disparity"
        m["体型差"] = "Body Size Disparity"
        m["體型差"] = "Body Size Disparity"
        m["body size disparity"] = "Body Size Disparity"
        m["赤ちゃんプレイ"] = "Babyplay"
        m["婴儿play"] = "Babyplay"
        m["嬰兒play"] = "Babyplay"
        m["babyplay"] = "Babyplay"
        m["獣人"] = "Beastkin"
        m["兽人"] = "Beastkin"
        m["獸人"] = "Beastkin"
        m["beastkin"] = "Beastkin"
        m["儿童绘本"] = "儿童绘本"
        m["兒童繪本"] = "儿童绘本"
        m["铁路"] = "铁路"
        m["鐵路"] = "铁路"
        m["占卜"] = "占卜"
        m["素材集"] = "素材集"
        m["自我启发"] = "自我启发"
        m["自我啓發"] = "自我启发"
        m["有声书"] = "有声书"
        m["有聲書"] = "有声书"
        m["添い寝"] = "Co-sleeping"
        m["陪睡"] = "Co-sleeping"
        m["co-sleeping"] = "Co-sleeping"
        m["キス"] = "Kissing"
        m["亲吻"] = "Kissing"
        m["親吻"] = "Kissing"
        m["kissing"] = "Kissing"
        m["耳ふー"] = "Ear Blowing"
        m["吹耳朵"] = "Ear Blowing"
        m["ear blowing"] = "Ear Blowing"
        m["睡眠導入"] = "Sleep Induction"
        m["助眠"] = "Sleep Induction"
        m["sleep induction"] = "Sleep Induction"
        m["ゲップ"] = "Burping"
        m["打嗝"] = "Burping"
        m["burping"] = "Burping"
        m["感覚遮断"] = "Sensory Deprivation"
        m["感官屏蔽"] = "Sensory Deprivation"
        m["sensory deprivation"] = "Sensory Deprivation"
        m["人格排泄"] = "Personality Excretion"
        m["personality excretion"] = "Personality Excretion"
        m["bss"] = "BSS / Thwarted Love"
        m["bss/暗恋被抢"] = "BSS / Thwarted Love"
        m["bss/暗戀被搶"] = "BSS / Thwarted Love"
        m["bss / thwarted love"] = "BSS / Thwarted Love"
        m["スワッピング"] = "Partner Swapping"
        m["换偶"] = "Partner Swapping"
        m["換偶"] = "Partner Swapping"
        m["partner swapping"] = "Partner Swapping"
        m["亀頭責め"] = "Glans Stimulation"
        m["龟头刺激"] = "Glans Stimulation"
        m["龜頭刺激"] = "Glans Stimulation"
        m["glans stimulation"] = "Glans Stimulation"
        m["淫紋"] = "Womb Tattoo / Lust Crest"
        m["淫纹"] = "Womb Tattoo / Lust Crest"
        m["womb tattoo / lust crest"] = "Womb Tattoo / Lust Crest"
        m["喘ぎ真似"] = "Moan Imitation"
        m["模仿娇喘"] = "Moan Imitation"
        m["模仿嬌喘"] = "Moan Imitation"
        m["moan imitation"] = "Moan Imitation"
        m["敬語"] = "Formal Speech"
        m["敬语"] = "Formal Speech"
        m["formal speech"] = "Formal Speech"
        m["溺愛"] = "Infatuation"
        m["溺爱"] = "Infatuation"
        m["infatuation"] = "Infatuation"
        m["両片思い"] = "Mutual Unrequited Love"
        m["双向暗恋"] = "Mutual Unrequited Love"
        m["雙向暗戀"] = "Mutual Unrequited Love"
        m["mutual unrequited love"] = "Mutual Unrequited Love"
        m["受け優位"] = "Power Bottom"
        m["受方主导"] = "Power Bottom"
        m["受方主導"] = "Power Bottom"
        m["power bottom"] = "Power Bottom"
        m["マッサージ"] = "Massage"
        m["按摩"] = "Massage"
        m["massage"] = "Massage"
        m["ダウナー"] = "Languid"
        m["阴郁系"] = "Languid"
        m["陰鬱系"] = "Languid"
        m["languid"] = "Languid"
        m["常識改変"] = "Altered Sense of Normal"
        m["常识改变"] = "Altered Sense of Normal"
        m["常識改變"] = "Altered Sense of Normal"
        m["altered sense of normal"] = "Altered Sense of Normal"
        m["人外"] = "Non-human"
        m["non-human"] = "Non-human"
        m["ai"] = "AI"
        m["乙女向"] = "乙女向"
    }
}
