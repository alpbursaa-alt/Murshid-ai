package com.example.data.repository

import com.example.domain.model.TajweedCategory
import com.example.domain.model.TajweedExampleTerm
import com.example.domain.model.TajweedLevel
import com.example.domain.model.TajweedQuizQuestion
import com.example.domain.model.TajweedTopic

/**
 * Scholarly, reviewable Turkish Tajweed curriculum covering all 13 canonical modules
 * ordered as a structured learning path from Beginner to Advanced.
 * Sources: el-Mukaddimetü'l-Cezeriyye (İbnü'l-Cezerî), Tuhfetü'l-Etfâl (el-Cemzûrî),
 * Diyanet İşleri Başkanlığı Tecvid Rehberi.
 */
object TajweedCurriculumDataSource {
    private const val FATIHA_1_MP3 = "https://everyayah.com/data/Alafasy_128kbps/001001.mp3"
    private const val FATIHA_2_MP3 = "https://everyayah.com/data/Alafasy_128kbps/001002.mp3"
    private const val FATIHA_4_MP3 = "https://everyayah.com/data/Alafasy_128kbps/001004.mp3"
    private const val FATIHA_6_MP3 = "https://everyayah.com/data/Alafasy_128kbps/001006.mp3"
    private const val FATIHA_7_MP3 = "https://everyayah.com/data/Alafasy_128kbps/001007.mp3"
    private const val RECITER_ALAFASY = "Mişârî el-Afâsî (Doğrulanmış Referans Kayıt)"

    val allTopics: List<TajweedTopic> = listOf(
        TajweedTopic(
            id = "makharij",
            titleTr = "Mahâric-i Hurûf (Harflerin Çıkış Yerleri)",
            subtitleArabic = "مَخَارِجُ الْحُرُوفِ",
            category = TajweedCategory.ARTICULATION,
            level = TajweedLevel.BEGINNER,
            shortDescriptionTr = "28 Arapça harfin 5 ana mahreç bölgesinden doğru çıkarılması.",
            detailedExplanationTr = "Mahreç, harfin sesinin doğduğu ve diğer harflerden ayırt edildiği noktadır. Klasik kıraat âlimleri ana mahreç bölgelerini beş başlıkta toplar: Cevf (ağız-boğaz boşluğu), Halk (boğaz), Lisân (dil), Şefeteyn (dudaklar) ve Hayşûm (geniz). Her harfi kendi mahrecinden çıkarmak açık okuma hatalarını (lahn-ı celî) önler.",
            articulationPointTr = "Cevf (ağız-boğaz boşluğu), Halk (alt/orta/üst boğaz), Lisân (dil kökü, ortası, yanları, ucu), Şefeteyn (dudaklar) ve Hayşûm (geniz).",
            sourceReferenceTr = "İbnü'l-Cezerî, el-Mukaddimetü'l-Cezeriyye (Bâbü Mehârici'l-Hurûf); Diyanet Tecvid Rehberi",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("أ هـ  •  ع ح  •  غ خ", "Boğaz Harfleri (Halk)", "Boğazın alt, orta ve üst bölgesinden sırasıyla çıkar."),
                TajweedExampleTerm("ب م و ف", "Dudak Harfleri (Şefeteyn)", "İki dudak kapanışı, yuvarlanması veya alt dudak-üst diş teması."),
                TajweedExampleTerm("ق ك  •  ض ل ر", "Dil Harfleri (Lisân)", "Dil kökü, ortası, yanları ve ucunun damak ve dişlerle teması."),
                TajweedExampleTerm("ا و ي", "Cevf (Med) Harfleri", "Ağız ve boğaz boşluğundan kesintisiz uzatılarak çıkarılır.")
            ),
            commonMistakesTr = listOf(
                "Boğaz harfleri olan ح ve خ seslerini Türkçe 'h' sesiyle karıştırmak.",
                "Peltek harflerde (ث ذ ظ) dil ucunu üst ön dişlere değdirmeden ıslıklı ses üretmek.",
                "Kalın ve ince harfleri aynı ağız açıklığıyla seslendirmek."
            ),
            practiceStepsTr = listOf(
                "Aşağıdaki şematik mahreç diyagramında 5 ana bölgeye dokunup harfleri incele.",
                "Harfi başına fethalı hemze ekleyerek sâkin hâlde oku (أَبْ، أَتْ، أَحْ).",
                "Doğrulanmış kâri kaydını dinleyip aynı harfleri yavaşça tekrar et."
            ),
            referenceAudioUrl = FATIHA_1_MP3,
            referenceAudioLabelTr = "Fâtiha 1:1 — $RECITER_ALAFASY",
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "mk_1",
                    questionTr = "Klasik tecvid kaynaklarına göre ana mahreç bölgesi sayısı kaçtır?",
                    optionsTr = listOf("3", "5", "7", "10"),
                    correctOptionIndex = 1,
                    explanationTr = "Cevf, Halk, Lisân, Şefeteyn ve Hayşûm olmak üzere 5 ana mahreç bölgesi vardır."
                ),
                TajweedQuizQuestion(
                    id = "mk_2",
                    questionTr = "Aşağıdaki harflerden hangisi boğaz (Halk) harflerindendir?",
                    arabicPrompt = "ح  •  ب  •  ف",
                    optionsTr = listOf("ب (Bâ)", "ف (Fâ)", "ح (Hâ)", "م (Mîm)"),
                    correctOptionIndex = 2,
                    explanationTr = "ح harfi boğazın orta kısmından (vasatu'l-halk) çıkar."
                )
            ),
            orderIndex = 1
        ),
        TajweedTopic(
            id = "noon_sakinah",
            titleTr = "Nûn-ı Sâkin ve Tenvîn Kuralları (Genel Çerçeve)",
            subtitleArabic = "أَحْكَامُ النُّونِ السَّاكِنَةِ وَالتَّنْوِينِ",
            category = TajweedCategory.NOON_TANWEEN,
            level = TajweedLevel.BEGINNER,
            shortDescriptionTr = "Sâkin nûn (نْ) ve tenvînin ardından gelen harfe göre uygulanan 4 temel hüküm.",
            detailedExplanationTr = "Harekesiz nûn (نْ) veya kelime sonundaki tenvînden (ـً ـٍ ـٌ) sonra gelen 28 Arapça harfe göre dört temel tecvid kuralı doğar: İzhâr (açık okuma), İdğâm (katma), İklâb (mîm'e çevirme) ve İhfâ (gizleme). Bu kuralları topluca kavramak, sonraki derslerin temelini oluşturur.",
            articulationPointTr = "Dil ucu ve üst ön diş etleri (ن) ile geniz boşluğu (Hayşûm).",
            sourceReferenceTr = "Süleyman el-Cemzûrî, Tuhfetü'l-Etfâl (Ahkâmü'n-Nûni's-Sâkineti ve't-Tenvîn)",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("ء هـ ع ح غ خ", "İzhâr (6 harf)", "Nûn sesi net ve gunnesiz okunur."),
                TajweedExampleTerm("ي ر م ل و ن", "İdğâm (6 harf)", "Gunneli veya gunnesiz katma yapılır."),
                TajweedExampleTerm("ب", "İklâb (1 harf)", "Nûn sesi hafif bir mîm'e çevrilip gunne ile okunur."),
                TajweedExampleTerm("ت ث ج د ذ ز س ش ص ض ط ظ ف ق ك", "İhfâ (15 harf)", "İzhâr ile idğâm arası gizlenerek okunur.")
            ),
            commonMistakesTr = listOf(
                "Tenvîn ile sâkin nûn'un aynı hükümlere tabi olduğunu unutmak.",
                "Bir sonraki harfe bakmadan tüm sâkin nûnları aynı şekilde okumak."
            ),
            practiceStepsTr = listOf(
                "6 + 6 + 1 + 15 = 28 harf dağılımını zihninde gruplandır.",
                "Bir sonraki dört derste her bir kuralı örnekleriyle ayrı ayrı pekiştir."
            ),
            referenceAudioUrl = FATIHA_7_MP3,
            referenceAudioLabelTr = "Fâtiha 1:7 (أَنْعَمْتَ — İzhâr örneği) — $RECITER_ALAFASY",
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "ns_1",
                    questionTr = "Sâkin nûn ve tenvîn kurallarının tamamı kaç ana başlıkta toplanır?",
                    optionsTr = listOf("2", "3", "4", "6"),
                    correctOptionIndex = 2,
                    explanationTr = "İzhâr, İdğâm, İklâb ve İhfâ olmak üzere 4 ana hüküm vardır."
                ),
                TajweedQuizQuestion(
                    id = "ns_2",
                    questionTr = "İklâb kuralı hangi harfte uygulanır?",
                    optionsTr = listOf("ر (Râ)", "ب (Bâ)", "ح (Hâ)", "س (Sîn)"),
                    correctOptionIndex = 1,
                    explanationTr = "Sâkin nûn veya tenvînden sonra sadece ب harfi geldiğinde İklâb uygulanır."
                )
            ),
            orderIndex = 2
        ),
        TajweedTopic(
            id = "izhar",
            titleTr = "İzhâr (Açık ve Net Okuma)",
            subtitleArabic = "الْإِظْهَارُ",
            category = TajweedCategory.NOON_TANWEEN,
            level = TajweedLevel.BEGINNER,
            shortDescriptionTr = "Sâkin nûn veya tenvînin 6 boğaz harfi önünde gunnesiz ve net okunması.",
            detailedExplanationTr = "İzhâr-ı Halkî, sâkin nûn (نْ) veya tenvînden sonra altı boğaz harfinden (ء هـ ع ح غ خ) biri geldiğinde nûn sesini kendi mahrecinden açık, net ve uzatmadan okumaktır.",
            articulationPointTr = "Dil ucu üst ön diş etine net temas eder; hemen ardından boğaz harfi okunur.",
            sourceReferenceTr = "Tuhfetü'l-Etfâl; Diyanet Tecvid Rehberi",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("أَنْعَمْتَ", "Fâtiha 1:7 Örneği", "نْ harfinden sonra boğaz harfi ع geldiği için açık ve net okunur.", "Fâtiha 1:7", FATIHA_7_MP3, RECITER_ALAFASY),
                TajweedExampleTerm("ء هـ ع ح غ خ", "6 Boğaz Harfi", "Nûn sesini saklamadan ve kalkale yapmadan temiz biçimde ayır.")
            ),
            commonMistakesTr = listOf(
                "Sâkin nûn üzerinde duraklayıp nefes kesmek (sekte benzeri duruş).",
                "Nûn sesini gereksiz uzatarak ihfâya yaklaştırmak."
            ),
            practiceStepsTr = listOf(
                "Fâtiha 1:7'deki أَنْعَمْتَ kelimesini referans kayıttan dinle.",
                "Nûn sesini net söyleyip hiç ara vermeden ع harfine geç."
            ),
            referenceAudioUrl = FATIHA_7_MP3,
            referenceAudioLabelTr = "Fâtiha 1:7 (أَنْعَمْتَ) — $RECITER_ALAFASY",
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "iz_1",
                    questionTr = "Fâtiha 1:7'deki أَنْعَمْتَ kelimesinde neden İzhâr uygulanır?",
                    arabicPrompt = "أَنْعَمْتَ",
                    optionsTr = listOf("Sâkin nûn'dan sonra ع geldiği için", "Mîm şeddeli olduğu için", "Harf-i med olduğu için", "Râ sâkin olduğu için"),
                    correctOptionIndex = 0,
                    explanationTr = "ع boğaz harfidir; sâkin nûn'dan sonra geldiğinde İzhâr-ı Halkî yapılır."
                )
            ),
            orderIndex = 3
        ),
        TajweedTopic(
            id = "idgham",
            titleTr = "İdğâm Kuralları (Katma / Birleştirme)",
            subtitleArabic = "الْإِدْغَامُ",
            category = TajweedCategory.NOON_TANWEEN,
            level = TajweedLevel.BEGINNER,
            shortDescriptionTr = "Sâkin nûn veya tenvînin ي ر م ل و ن harflerine gunneli veya gunnesiz katılması.",
            detailedExplanationTr = "İdğâm, sâkin nûn veya tenvînden sonra 'يَرْمُلُونَ' harflerinden biri geldiğinde iki sesi tek bir şeddeli harf gibi birleştirmektir. 'ي ن م و' harflerinde genizden 2 hareke gunne ile (İdğâm ma'al-gunne), 'ل ر' harflerinde ise gunnesiz (İdğâm bilâ-gunne) okunur.",
            articulationPointTr = "Birinci harfin mahrecinden ikinci harfin mahrecine kesintisiz geçiş; gunneli türde Hayşûm eşlik eder.",
            sourceReferenceTr = "Tuhfetü'l-Etfâl; Diyanet Tecvid Rehberi",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("ي ن م و", "İdğâm ma'al-Gunne", "Genizden yaklaşık 2 hareke süresince yumuşak bir gunne ile katma."),
                TajweedExampleTerm("ل ر", "İdğâm bilâ-Gunne", "Gunne yapmadan doğrudan lâm veya râ harfini şeddeleyerek geçiş.")
            ),
            commonMistakesTr = listOf(
                "ل ve ر harflerinde gereksiz geniz sesi bırakmak.",
                "Aynı kelime içindeki istisnaları (الدُّنْيَا، بُنْيَانٌ) idğâm sanmak."
            ),
            practiceStepsTr = listOf(
                "ي ن م و ile ل ر gruplarını iki ayrı örnekte art arda oku.",
                "Gunneli idğâmda sürenin dengeli (2 hareke) olmasına dikkat et."
            ),
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "id_1",
                    questionTr = "İdğâm bilâ-gunne (gunnesiz katma) hangi iki harfte uygulanır?",
                    optionsTr = listOf("م و", "ل ر", "ي ن", "ب ف"),
                    correctOptionIndex = 1,
                    explanationTr = "ل ve ر harfleri geldiğinde gunne yapılmadan idğâm bilâ-gunne uygulanır."
                )
            ),
            orderIndex = 4
        ),
        TajweedTopic(
            id = "iqlab",
            titleTr = "İklâb (Mîm'e Çevirme)",
            subtitleArabic = "الْإِقْلَابُ",
            category = TajweedCategory.NOON_TANWEEN,
            level = TajweedLevel.BEGINNER,
            shortDescriptionTr = "Sâkin nûn veya tenvînin ب harfi önünde hafif bir mîm sesine çevrilerek gunneli okunması.",
            detailedExplanationTr = "Sâkin nûn (نْ) veya tenvînden sonra sadece ب harfi geldiğinde, nûn sesi gizli/hafif bir mîm (م) sesine dönüştürülür ve genizden yaklaşık 2 hareke gunne ile okunur. Mushaf'ta bu noktalarda küçük bir م işareti yer alır.",
            articulationPointTr = "Dudaklar birbirine bastırılmadan hafifçe temas ederken ses genizden (Hayşûm) tutulur.",
            sourceReferenceTr = "Tuhfetü'l-Etfâl; Diyanet Tecvid Rehberi",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("مِنْ بَعْدِ", "Klasik İklâb Örneği", "Nûn sesi hafif bir mîm sesine dönüşür ve gunne ile tutulur.")
            ),
            commonMistakesTr = listOf(
                "Dudakları aşırı sıkıp keskin ve baskılı mîm sesi çıkarmak.",
                "Gunne süresini tamamen atlayarak hızlıca ب harfine geçmek."
            ),
            practiceStepsTr = listOf(
                "مِنْ بَعْدِ ifadesinde dudaklarını yumuşakça yaklaştırarak gunne tut.",
                "Sesi burundan hissederek dengeli biçimde ب harfine bağla."
            ),
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "iq_1",
                    questionTr = "İklâb sırasında sâkin nûn hangi harfin sesine çevrilir?",
                    optionsTr = listOf("Lâm (ل)", "Mîm (م)", "Vâv (و)", "Râ (ر)"),
                    correctOptionIndex = 1,
                    explanationTr = "İklâb'da nûn sesi hafif bir mîm sesine çevrilip gunne ile okunur."
                )
            ),
            orderIndex = 5
        ),
        TajweedTopic(
            id = "ikhfa",
            titleTr = "İhfâ (Gizleyerek Okuma)",
            subtitleArabic = "الْإِخْفَاءُ",
            category = TajweedCategory.NOON_TANWEEN,
            level = TajweedLevel.BEGINNER,
            shortDescriptionTr = "Sâkin nûn veya tenvînin 15 ihfâ harfi önünde izhâr ile idğâm arası gizlenmesi.",
            detailedExplanationTr = "İhfâ, sâkin nûn veya tenvînden sonra izhâr, idğâm ve iklâb dışındaki 15 harf geldiğinde uygulanır. Dil nûn mahrecine yapıştırılmaz; bir sonraki harfin mahrecine yakın tutularak genizden 2 hareke gunne ile okunur.",
            articulationPointTr = "Dil bir sonraki harfin mahrecine yaklaşırken geniz (Hayşûm) aktif olarak tınlar.",
            sourceReferenceTr = "Tuhfetü'l-Etfâl; Diyanet Tecvid Rehberi",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("ت ث ج د ذ ز س ش ص ض ط ظ ف ق ك", "15 İhfâ Harfi", "Her harfte dil bir sonraki harfin çıkış noktasına hazırlanır."),
                TajweedExampleTerm("ص ض ط ظ ق", "Kalın İhfâ", "Bu beş kalın harften önce gelen gunne dolgun ve kalın duyulur.")
            ),
            commonMistakesTr = listOf(
                "Dili üst diş etlerine yapıştırıp açık nûn sesi (izhâr) çıkarmak.",
                "İnce ihfâ harflerinden önce kalın gunne yapmak."
            ),
            practiceStepsTr = listOf(
                "Bir ince, bir kalın ihfâ harfi seçerek gunne tını farkını karşılaştır.",
                "Gunne süresini iki hareke ölçüsünde sabit tut."
            ),
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "ik_1",
                    questionTr = "İhfâ kuralında dilin konumu nasıl olmalıdır?",
                    optionsTr = listOf("Üst diş etine sıkıca yapışık", "Bir sonraki harfin mahrecine yakın", "Ağız tabanında hareketsiz", "Alt dişlerin arkasında kilitli"),
                    correctOptionIndex = 1,
                    explanationTr = "Dil nûn mahrecine tam yapışmaz; sonraki harfin çıkış yerine yakın bekletilir."
                )
            ),
            orderIndex = 6
        ),
        TajweedTopic(
            id = "qalqalah",
            titleTr = "Kalkale (Sesi Hafifçe Çarpıtma / Yankı)",
            subtitleArabic = "الْقَلْقَلَةُ",
            category = TajweedCategory.MADD_STOP,
            level = TajweedLevel.BEGINNER,
            shortDescriptionTr = "ق ط ب ج د harfleri sâkin okunduğunda mahreçten hafif titreşimli ayrılış.",
            detailedExplanationTr = "Kalkale, 'قُطْبُ جَدٍّ' (ق ط ب ج د) harflerinden biri cezimli veya vakıf sebebiyle sâkin olduğunda sesin mahreçte sıkışmasını önlemek için verilen hafif yankılı ayrılıştır. Hareke eklenmeden saf bir titreşimle yapılır.",
            articulationPointTr = "Harfin kendi mahreci (dil kökü, dil ortası, dil ucu veya dudak) sıkışmadan aniden açılır.",
            sourceReferenceTr = "el-Mukaddimetü'l-Cezeriyye; Diyanet Tecvid Rehberi",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("قُطْبُ جَدٍّ", "5 Kalkale Harfi", "Kelime ortasında hafif (suğrâ), duruşta daha belirgin (kübrâ).")
            ),
            commonMistakesTr = listOf(
                "Kalkale yerine harfi fetha (e/a) gibi harekeli okumak.",
                "Kalkale harfi dışındaki harflerde yankı üretmek."
            ),
            practiceStepsTr = listOf(
                "İhlâs suresinin sonundaki vakıflarda (أَحَدْ، صَمَدْ) kalkaleyi sakin biçimde uygula.",
                "Yankının yeni bir hece veya hareke oluşturmadığını kontrol et."
            ),
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "qq_1",
                    questionTr = "Aşağıdakilerden hangisi kalkale harflerini bir arada verir?",
                    optionsTr = listOf("يَرْمُلُونَ", "قُطْبُ جَدٍّ", "فَحَثَّهُ شَخْصٌ", "خُصَّ ضَغْطٍ قِظْ"),
                    correctOptionIndex = 1,
                    explanationTr = "Beş kalkale harfi 'قُطْبُ جَدٍّ' (ق ط ب ج د) formülüyle hatırlanır."
                )
            ),
            orderIndex = 7
        ),
        TajweedTopic(
            id = "sifat",
            titleTr = "Sıfât-ı Hurûf (Harflerin Sıfatları)",
            subtitleArabic = "صِفَاتُ الْحُرُوفِ",
            category = TajweedCategory.ARTICULATION,
            level = TajweedLevel.INTERMEDIATE,
            shortDescriptionTr = "Aynı mahreçten çıkan harfleri birbirinden ayıran kalınlık, nefes ve şiddet nitelikleri.",
            detailedExplanationTr = "Harflerin sıfatları, mahrecin ötesinde sese karakter kazandıran özelliklerdir. Zıtlı sıfatlar (Hems/Cehr, Şiddet/Rihvet, İsti'lâ/İstifâl, Itbâk/İnfitâh) ve zıtsız sıfatlar (Kalkale, Safîr, Tefeşşî, İstitâle, Ğunne) doğru tilavetin temelidir.",
            articulationPointTr = "Harf mahrecindeki hava akışı, ses teli titreşimi ve dil kökünün yükselme derecesiyle şekillenir.",
            sourceReferenceTr = "İbnü'l-Cezerî, el-Mukaddimetü'l-Cezeriyye (Bâbü Sıfâti'l-Hurûf)",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("خُصَّ ضَغْطٍ قِظْ", "İsti'lâ (Kalın Harfler)", "Dil kökünün damağa doğru yükselmesiyle kalın okunan 7 harf."),
                TajweedExampleTerm("فَحَثَّهُ شَخْصٌ سَكَتَ", "Hems (Nefesli Harfler)", "Harf okunurken nefesin akışına izin veren 10 harf."),
                TajweedExampleTerm("ط ظ ص ض", "Itbâk Harfleri", "Dilin büyük bölümünün üst damağa kapanarak sesin dolgunlaştığı harfler.")
            ),
            commonMistakesTr = listOf(
                "İsti'lâ harflerini kesralı geldiklerinde gereğinden fazla inceltmek.",
                "Aynı mahreçten çıkan س ve ص gibi harflerde sıfat farkını kaybetmek."
            ),
            practiceStepsTr = listOf(
                "İnce ve kalın çiftleri (ت / ط، س / ص، د / ض، ك / ق) art arda oku.",
                "Kalın harfte dudakları öne uzatmadan dil kökünü yükseltmeye odaklan."
            ),
            referenceAudioUrl = FATIHA_6_MP3,
            referenceAudioLabelTr = "Fâtiha 1:6 (الصِّرَاطَ — İsti'lâ/Itbâk) — $RECITER_ALAFASY",
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "sf_1",
                    questionTr = "İsti'lâ (kalınlık) sıfatına sahip kaç Arapça harf vardır?",
                    optionsTr = listOf("5", "7", "10", "15"),
                    correctOptionIndex = 1,
                    explanationTr = "'خُصَّ ضَغْطٍ قِظْ' grubunda toplanan 7 isti'lâ harfi vardır."
                )
            ),
            orderIndex = 8
        ),
        TajweedTopic(
            id = "meem_sakinah",
            titleTr = "Mîm-i Sâkin Kuralları",
            subtitleArabic = "أَحْكَامُ الْمِيمِ السَّاكِنَةِ",
            category = TajweedCategory.NOON_TANWEEN,
            level = TajweedLevel.INTERMEDIATE,
            shortDescriptionTr = "Sâkin mîm (مْ) harfinin İhfâ-i Şefevî, İdğâm-ı Misleyn ve İzhâr-ı Şefevî hükümleri.",
            detailedExplanationTr = "Harekesiz mîm (مْ) harfinden sonra gelen harfe göre üç hüküm uygulanır: ب gelirse İhfâ-i Şefevî (gunneli dudak ihfâsı), yine م gelirse İdğâm-ı Misleyn ma'al-gunne (şeddeli gunneli birleştirme), geri kalan 26 harfte ise İzhâr-ı Şefevî (açık ve net okuma) yapılır.",
            articulationPointTr = "Dudaklar (Şefeteyn) ve İhfâ/İdğâm durumlarında geniz boşluğu (Hayşûm).",
            sourceReferenceTr = "Tuhfetü'l-Etfâl (Ahkâmü'l-Mîmi's-Sâkine); Diyanet Tecvid Rehberi",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("مْ + ب", "İhfâ-i Şefevî", "Dudaklar yumuşakça kapanarak 2 hareke gunne ile gizli geçiş."),
                TajweedExampleTerm("مْ + م", "İdğâm-ı Misleyn ma'al-Gunne", "İki mîm şeddeli birleştirilip 2 hareke gunne tutulur."),
                TajweedExampleTerm("عَلَيْهِمْ غَيْرِ", "İzhâr-ı Şefevî (Fâtiha 1:7)", "Özellikle و ve ف harflerinden önce açık mîm okumaya özen gösterilir.", "Fâtiha 1:7", FATIHA_7_MP3, RECITER_ALAFASY)
            ),
            commonMistakesTr = listOf(
                "Sâkin mîm'den sonra و veya ف geldiğinde mîm'i gizlemek.",
                "İzhâr-ı Şefevî'de mîm üzerinde gereğinden fazla gunne tutmak."
            ),
            practiceStepsTr = listOf(
                "Fâtiha 1:7'deki عَلَيْهِمْ kelimesini takip eden harfle net birleştirerek oku.",
                "Üç kuralı ayırt etmek için ب، م ve و/ف örneklerini arka arkaya çalış."
            ),
            referenceAudioUrl = FATIHA_7_MP3,
            referenceAudioLabelTr = "Fâtiha 1:7 (عَلَيْهِمْ) — $RECITER_ALAFASY",
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "ms_1",
                    questionTr = "Sâkin mîm'den sonra yine م harfi geldiğinde hangi kural uygulanır?",
                    optionsTr = listOf("İzhâr-ı Halkî", "İdğâm-ı Misleyn ma'al-Gunne", "İklâb", "Kalkale"),
                    correctOptionIndex = 1,
                    explanationTr = "İki mîm birleşir ve 2 hareke gunne ile İdğâm-ı Misleyn ma'al-gunne uygulanır."
                )
            ),
            orderIndex = 9
        ),
        TajweedTopic(
            id = "madd",
            titleTr = "Med Çeşitleri (Uzatma Kuralları)",
            subtitleArabic = "أَحْكَامُ الْمَدِّ",
            category = TajweedCategory.MADD_STOP,
            level = TajweedLevel.INTERMEDIATE,
            shortDescriptionTr = "Med harfleri (ا و ي) ile sebeb-i med (hemze veya sükûn) buluştuğunda uzatma ölçüleri.",
            detailedExplanationTr = "Med, sesi harf-i med (ا و ي) üzerinde ölçülü biçimde uzatmaktır. Sebebi bulunmayan doğal uzatma Med Tabiî (2 hareke) adını alır. Hemze veya sükûn geldiğinde Med Muttasıl, Med Munfasıl, Med Ârız, Med Lîn ve Med Lâzım gibi fer'î medler oluşur.",
            articulationPointTr = "Cevf (ağız ve boğaz boşluğu) boyunca ses kesintisiz ve berrak uzatılır.",
            sourceReferenceTr = "Tuhfetü'l-Etfâl (Aksâmü'l-Med); Diyanet Tecvid Rehberi",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("مَالِكِ", "Med Tabiî (2 hareke)", "Doğal ve dengeli uzatma.", "Fâtiha 1:4", FATIHA_4_MP3, RECITER_ALAFASY),
                TajweedExampleTerm("وَلَا الضَّالِّينَ", "Med Lâzım (6 hareke)", "Med harfinden sonra şeddeli sükûn geldiği için 6 hareke uzatılır.", "Fâtiha 1:7", FATIHA_7_MP3, RECITER_ALAFASY),
                TajweedExampleTerm("الْعَالَمِينَ", "Med Ârız (2/4/6 hareke)", "Duruş sebebiyle oluşan geçici sükûn.", "Fâtiha 1:2", FATIHA_2_MP3, RECITER_ALAFASY)
            ),
            commonMistakesTr = listOf(
                "Med Tabiî'yi 1 hareke gibi kısa kesip ritmi bozmak.",
                "Med Ârız duruşlarında aynı tilavette tutarsız süreler kullanmak."
            ),
            practiceStepsTr = listOf(
                "Fâtiha 1:2 ve 1:7'yi referans kayıttan dinleyip uzatma sürelerini karşılaştır.",
                "Sesi genze kaçırmadan temiz biçimde ağız boşluğunda uzat."
            ),
            referenceAudioUrl = FATIHA_7_MP3,
            referenceAudioLabelTr = "Fâtiha 1:7 (الضَّالِّينَ — Med Lâzım) — $RECITER_ALAFASY",
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "md_1",
                    questionTr = "Med Tabiî'nin temel uzatma ölçüsü kaç harekedir?",
                    optionsTr = listOf("1 hareke", "2 hareke", "4 hareke", "6 hareke"),
                    correctOptionIndex = 1,
                    explanationTr = "Med Tabiî, doğal olarak 2 hareke (bir elif miktarı) uzatılır."
                )
            ),
            orderIndex = 10
        ),
        TajweedTopic(
            id = "ghunnah",
            titleTr = "Ğunne (Geniz Sesi)",
            subtitleArabic = "الْغُنَّةُ",
            category = TajweedCategory.ARTICULATION,
            level = TajweedLevel.INTERMEDIATE,
            shortDescriptionTr = "Şeddeli nûn (نّ) ve şeddeli mîm (مّ) başta olmak üzere genizden gelen 2 harekelik tını.",
            detailedExplanationTr = "Ğunne, nûn ve mîm harflerinin zatında bulunan, Hayşûm (geniz) bölgesinden çıkan yumuşak ve ölçülü sestir. En belirgin mertebesi şeddeli نّ ve مّ harflerinde görülür; yaklaşık 2 hareke boyunca temiz biçimde tutulur.",
            articulationPointTr = "Hayşûm (burun boşluğu / geniz bölgesi).",
            sourceReferenceTr = "el-Mukaddimetü'l-Cezeriyye; Diyanet Tecvid Rehberi",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("إِنَّ  •  ثُمَّ", "Şeddeli Nûn ve Mîm", "En güçlü (ekmel) gunne mertebesi, yaklaşık 2 hareke tutulur.")
            ),
            commonMistakesTr = listOf(
                "Şeddeli نّ ve مّ harflerini gunnesiz ve hızlıca okumak.",
                "Ğunneyi tüm kelimeye veya med harflerine yaymak."
            ),
            practiceStepsTr = listOf(
                "Burnunu hafifçe tutup bırakarak sesin gerçekten genizden geldiğini doğrula.",
                "Med harflerinde geniz tınısı olmadığından emin ol."
            ),
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "gh_1",
                    questionTr = "Ğunne sesi hangi mahreç bölgesinden çıkar?",
                    optionsTr = listOf("Cevf", "Halk", "Hayşûm", "Lisân"),
                    correctOptionIndex = 2,
                    explanationTr = "Ğunne, Hayşûm (geniz boşluğu) mahrecinden çıkan tınıdır."
                )
            ),
            orderIndex = 11
        ),
        TajweedTopic(
            id = "waqf",
            titleTr = "Vakıf ve İbtidâ (Duruş ve Başlama)",
            subtitleArabic = "الْوَقْفُ وَالْابْتِدَاءُ",
            category = TajweedCategory.MADD_STOP,
            level = TajweedLevel.ADVANCED,
            shortDescriptionTr = "Anlamı koruyarak nefes alma, doğru yerde durma ve yeniden başlama adabı.",
            detailedExplanationTr = "Vakıf, tilavet sırasında nefes almak için bir kelime üzerinde sesi ölçülü şekilde kesmektir. İbtidâ ise yeniden okumaya başlamaktır. Anlam bütünlüğünü korumak için vakf-ı tâm, kâfî, hasen ve kabîh ayrımlarını ve mushaftaki secâvend işaretlerini (م ط ج ز ص لا) bilmek önemlidir.",
            articulationPointTr = "Duruş yapılan son harf genellikle sükûnla okunur (tenvîn-i fetha hariç).",
            sourceReferenceTr = "İbnü'l-Cezerî, el-Mukaddimetü'l-Cezeriyye (Bâbü'l-Vakf ve'l-İbtidâ)",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("م  •  ط", "Lâzım / Mutlak Vakıf", "Anlam tamamlanmıştır; durmak gerekir veya tercih edilir."),
                TajweedExampleTerm("ج  •  لا", "Câiz / Geçiş İşareti", "ج'de durmak veya geçmek uygundur; لا'da anlam bozulacağından durulmaz.")
            ),
            commonMistakesTr = listOf(
                "لا işareti bulunan yerlerde veya anlamın kırıldığı ortalarda durup hemen ileri devam etmek.",
                "Nefes yetmediğinde durduktan sonra bir önceki uygun kelimeden almadan devam etmek."
            ),
            practiceStepsTr = listOf(
                "Durduğun yerden anlam bütünlüğünü kontrol ederek başla.",
                "Nefesini ayet sonuna kadar yetecek şekilde sakin planla."
            ),
            referenceAudioUrl = FATIHA_4_MP3,
            referenceAudioLabelTr = "Fâtiha 1:4 (Ayet sonu duruşu) — $RECITER_ALAFASY",
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "wq_1",
                    questionTr = "Mushafta 'لا' vakıf işareti genellikle ne anlama gelir?",
                    optionsTr = listOf("Mutlaka dur", "Anlam bozulmaması için durmadan geç", "6 hareke uzat", "Kalkale yap"),
                    correctOptionIndex = 1,
                    explanationTr = "'لا' (lâ tekıf), durulduğunda anlam eksik veya yanlış kalacağı için geçilmesini önerir."
                )
            ),
            orderIndex = 12
        ),
        TajweedTopic(
            id = "tafkheem_tarqeeq",
            titleTr = "Tefhîm ve Terkîk (Kalın ve İnce Okuma)",
            subtitleArabic = "التَّفْخِيمُ وَالتَّرْقِيقُ",
            category = TajweedCategory.ARTICULATION,
            level = TajweedLevel.ADVANCED,
            shortDescriptionTr = "İsti'lâ harflerinin kalınlığı, istifâl harflerinin inceliği ve ر / ل / ا istisnaları.",
            detailedExplanationTr = "Tefhîm, harfin sesini ağzı dolduracak şekilde kalın çıkarmak; Terkîk ise ince ve zarif okumaktır. Yedi isti'lâ harfi (خُصَّ ضَغْطٍ قِظْ) daima kalındır. Diğer harfler aslen incedir; ancak Râ (ر), Lafzatullah'taki Lâm (ل) ve Med elifi (ا) bulundukları hareke ve komşu harfe göre kalın veya ince okunur.",
            articulationPointTr = "Kalın okumada dil kökü üst damağa doğru yükselir; ince okumada ağız tabanında düz kalır.",
            sourceReferenceTr = "el-Mukaddimetü'l-Cezeriyye (Bâbü'r-Râât ve'l-Lâmât); Diyanet Tecvid Rehberi",
            keyLettersOrRules = listOf(
                TajweedExampleTerm("بِسْمِ ٱللَّهِ  •  رَبِّ", "Lafzatullah ve Râ", "Kesra sonrası ince (بِسْمِ ٱللَّهِ); fetha/damme sonrası kalın (رَبِّ).", "Fâtiha 1:1-1:2", FATIHA_1_MP3, RECITER_ALAFASY),
                TajweedExampleTerm("ٱلصِّرَاطَ", "İnce ve Kalın Uyumu", "Kalın ص/ط yanında bulunan ince harfleri kalınlaştırmamaya dikkat edilir.", "Fâtiha 1:6", FATIHA_6_MP3, RECITER_ALAFASY)
            ),
            commonMistakesTr = listOf(
                "بِسْمِ ٱللَّهِ derken Allah lafzının lâmını kalın okumak.",
                "Kalın harfin yanındaki ince harfi de yanlışlıkla kalınlaştırmak."
            ),
            practiceStepsTr = listOf(
                "Fâtiha 1:1'de بِسْمِ ٱللَّهِ ifadesinin ince lâmını referans kayıttan dinle.",
                "Fâtiha 1:2'deki رَبِّ kelimesinde râ'nın kalın çıkışını karşılaştır."
            ),
            referenceAudioUrl = FATIHA_2_MP3,
            referenceAudioLabelTr = "Fâtiha 1:2 (رَبِّ الْعَالَمِينَ) — $RECITER_ALAFASY",
            quizQuestions = listOf(
                TajweedQuizQuestion(
                    id = "tt_1",
                    questionTr = "بِسْمِ ٱللَّهِ okunurken Allah lafzındaki lâm (ل) nasıl okunur?",
                    arabicPrompt = "بِسْمِ ٱللَّهِ",
                    optionsTr = listOf("Kalın (Tefhîm)", "İnce (Terkîk)", "Gunneli", "Kalkaleli"),
                    correctOptionIndex = 1,
                    explanationTr = "Lafzatullah'tan önce kesra (بِسْمِ) geldiği için lâm ince (terkîk) okunur."
                )
            ),
            orderIndex = 13
        )
    )
}
