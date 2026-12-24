package com.gursoft.capytv.data

import com.gursoft.capytv.core.Time
import com.gursoft.capytv.core.t

/** Kendi listesi olmayan biri uygulamayı deneyebilsin diye: serbestçe dağıtılan filmler ve sınama yayınları. */
object Demo {
    private const val BBB = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
    private const val SINTEL = "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8"
    private const val TEARS = "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8"
    private const val APPLE = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8"
    private const val ED = "https://archive.org/download/ElephantsDream/ed_1024_512kb.mp4"

    fun catalog(s: String): Catalog {
        val open = t("Açık film", "Open movie")
        fun m(id: String, n: String, y: String, url: String, i: Info) = Movie("$s:m:$id", s, n, "", i.genre.substringBefore(','), 0.0, y, Time.utc(y.toInt(), 6, 1), url, info = i)
        return Catalog(
            listOf(
                Channel("$s:c:1", s, 1, t("Demo Sinema", "Demo Cinema"), "", "Film", TEARS, "demo1"),
                Channel("$s:c:2", s, 2, t("Demo Animasyon", "Demo Animation"), "", t("Çocuk", "Kids"), BBB, "demo2"),
                Channel("$s:c:3", s, 3, t("Demo Fantastik", "Demo Fantasy"), "", "Film", SINTEL, "demo3"),
                Channel("$s:c:4", s, 4, t("Yayın sınama", "Stream test"), "", t("Sınama", "Test"), APPLE, "demo4"),
            ),
            listOf(
                m("1", "Sintel", "2010", SINTEL, Info(t("Yalnız bir gezgin olan Sintel, yavruyken kurtardığı ejderhayı bulmak için dünyayı dolaşır.", "Sintel, a lonely wanderer, crosses the world to find the baby dragon she once saved."),
                    listOf("Halina Reijn", "Thom Hoffman"), "Colin Levy", t("Fantastik, animasyon", "Fantasy, animation"), 15, "2010", t("Hollanda", "Netherlands"))),
                m("2", "Tears of Steel", "2012", TEARS, Info(t("Bir grup savaşçı ve bilim insanı, dünyayı robotlardan kurtarmak için Amsterdam'daki Oude Kerk'te buluşur.", "Warriors and scientists gather at the Oude Kerk in Amsterdam to save the world from robots."),
                    listOf("Derek de Lint", "Sergio Hasselbaink", "Rogier Schippers", "Vanja Rukavina", "Denise Rebergen"), "Ian Hubert", t("Bilim kurgu", "Sci-fi"), 12, "2012", t("Hollanda", "Netherlands"))),
                m("3", "Big Buck Bunny", "2008", BBB, Info(t("İri ve iyi kalpli bir tavşan, kendisine sataşan üç kemirgene unutamayacakları bir ders verir.", "A big, kind rabbit teaches three bullying rodents a lesson."),
                    emptyList(), "Sacha Goedegebure", t("Aile, animasyon", "Family, animation"), 10, "2008", t("Hollanda", "Netherlands"))),
                m("4", "Elephants Dream", "2006", ED, Info(t("Emo ve Proog, dev bir makinenin içinde dolaşır; ikisi de aynı yeri bambaşka görür.", "Emo and Proog wander inside a giant machine that each of them sees differently."),
                    listOf("Tygo Gernandt", "Cas Jansen"), "Bassam Kurdali", t("Bilim kurgu, animasyon", "Sci-fi, animation"), 11, "2006", t("Hollanda", "Netherlands"))),
            ),
            listOf(Show("$s:s:1", s, t("Blender Açık Filmleri", "Blender Open Movies"), "", open, 0.0, "2006", Time.utc(2012, 6, 2),
                info = Info(t("Blender Vakfı'nın herkese açık dağıttığı kısa filmler.", "Short films released openly by the Blender Foundation."), genre = open), episodes = listOf(
                    Episode("$s:e:1", 1, 1, "Elephants Dream", ED, 11), Episode("$s:e:2", 1, 2, "Big Buck Bunny", BBB, 10),
                    Episode("$s:e:3", 1, 3, "Sintel", SINTEL, 15), Episode("$s:e:4", 1, 4, "Tears of Steel", TEARS, 12)))),
        )
    }

    fun programs(channel: Channel, now: Long): List<Program> {
        val names = when (channel.num) {
            1 -> listOf("Tears of Steel", t("Kısa film kuşağı", "Short film hour")); 2 -> listOf("Big Buck Bunny", t("Orman arkadaşları", "Forest friends"))
            3 -> listOf("Sintel", t("Ejderhanın izinde", "On the dragon's trail")); else -> listOf(t("Görüntü ve ses sınaması", "Picture and sound test"))
        }
        val from = Time.dayStart(now) - Time.DAY; val len = (40 + channel.num * 10) * Time.MIN
        return (0 until (3 * Time.DAY / len).toInt()).map { Program(from + it * len, from + (it + 1) * len, names[it % names.size]) }
    }
}
