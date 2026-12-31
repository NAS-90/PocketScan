package dev.xj16.pocketscan

import dev.xj16.pocketscan.ocr.ReceiptParser
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Belege in den weiteren unterstützten Sprachen: Summe, Währung und Datum müssen erkannt werden. */
class MultilingualParserTest {

    private fun check(raw: String, total: Long, currency: String?, date: LocalDate) {
        val p = ReceiptParser.parse(raw.trimIndent())
        assertEquals("total\n$raw", total, p.totalMinor)
        assertEquals("currency\n$raw", currency, p.currency)
        assertEquals("date\n$raw", date, p.date)
    }

    @Test fun italian() = check(
        """
        Ristorante Da Mario
        Via Roma 12
        SCONTRINO
        Data 14/03/2026
        Coperto 2,00
        Pizza Margherita 8,50
        Subtotale 10,50
        Mancia 1,00
        TOTALE EURO 10,50
        di cui IVA 10% 0,95
        Grazie
        """, 1050, "EUR", LocalDate.of(2026, 3, 14),
    )

    @Test fun french() = check(
        """
        Brasserie Le Central
        12 rue de la Paix
        Ticket de caisse
        Date 05/11/2026
        Plat du jour 14,50
        Sous-total 14,50
        Pourboire 1,50
        TOTAL TTC 14,50
        dont TVA 10% 1,32
        Merci de votre visite
        """, 1450, "EUR", LocalDate.of(2026, 11, 5),
    )

    @Test fun spanish() = check(
        """
        Restaurante La Plaza
        Recibo
        Fecha 22/09/2026
        Paella 18,00
        Propina 2,00
        Total a pagar 18,00
        IVA incluido 10%
        Gracias
        """, 1800, "EUR", LocalDate.of(2026, 9, 22),
    )

    @Test fun portuguese() = check(
        """
        Restaurante O Cantinho
        Fatura simplificada
        Data 03/08/2026
        Bacalhau 16,50
        Total a pagar 16,50
        IVA 13% 1,90
        Obrigado
        """, 1650, "EUR", LocalDate.of(2026, 8, 3),
    )

    @Test fun dutch() = check(
        """
        Café De Gouden Leeuw
        Kassabon
        Datum 17-06-2026
        Koffie 3,20
        Subtotaal 3,20
        Totaal te betalen 3,20
        BTW 9% 0,26
        Bedankt
        """, 320, "EUR", LocalDate.of(2026, 6, 17),
    )

    @Test fun danish() = check(
        """
        Cafe Hygge
        Kvittering
        Dato 12.10.2026
        Kaffe 45,00 kr
        I alt 45,00 kr
        Heraf moms 9,00
        Tak
        """, 4500, "DKK", LocalDate.of(2026, 10, 12),
    )

    @Test fun swedish() = check(
        """
        Kaffebar Fika
        Kvitto
        Datum 2026-04-02
        Kaffe 42,00
        Att betala 42,00 kr
        Varav moms 2,38
        Tack
        """, 4200, "SEK", LocalDate.of(2026, 4, 2),
    )

    @Test fun norwegian() = check(
        """
        Kafe Fjord
        Kvittering
        Dato 15.07.2026
        Kaffe 48,00
        Sum 48,00 kr
        MVA 12% 5,14
        Takk
        """, 4800, "NOK", LocalDate.of(2026, 7, 15),
    )

    @Test fun finnish() = check(
        """
        Kahvila Kulma
        Kuitti
        Päivämäärä 09.05.2026
        Kahvi 3,50
        Yhteensä 3,50 EUR
        ALV 14% 0,43
        Kiitos
        """, 350, "EUR", LocalDate.of(2026, 5, 9),
    )

    @Test fun polish() = check(
        """
        Restauracja Pod Kogutem
        Paragon fiskalny
        Data 20.02.2026
        Zupa 18,00
        Razem 18,00 zł
        PTU A 23% 3,37
        Dziękujemy
        """, 1800, "PLN", LocalDate.of(2026, 2, 20),
    )

    @Test fun hungarian() = check(
        """
        Étterem Gulyás
        Nyugta
        Dátum 2026.01.18
        Leves 1 200 Ft
        Összesen 1 200 Ft
        ÁFA 27%
        Köszönjük
        """, 120000, "HUF", LocalDate.of(2026, 1, 18),
    )

    @Test fun romanian() = check(
        """
        Restaurant La Cetate
        Bon fiscal
        Data 11.12.2025
        Ciorba 24,00 lei
        Total de plata 24,00 lei
        TVA 9% 1,98
        Multumim
        """, 2400, "RON", LocalDate.of(2025, 12, 11),
    )

    @Test fun latvian() = check(
        """
        Kafejnīca Rīga
        Čeks
        Datums 03.03.2026
        Kafija 2,50
        Kopā 2,50
        PVN 21% 0,43
        Paldies
        """, 250, "EUR", LocalDate.of(2026, 3, 3),
    )

    @Test fun lithuanian() = check(
        """
        Kavinė Vilnius
        Kvitas
        Data 2026-09-14
        Kava 2,80
        Iš viso 2,80
        PVM 21% 0,49
        Ačiū
        """, 280, "EUR", LocalDate.of(2026, 9, 14),
    )

    @Test fun luxembourgish() = check(
        """
        Café um Maart
        Quittung
        Datum 28.02.2026
        Kaffi 3,50
        Total 3,50
        TVA 17% 0,51
        Merci
        """, 350, "EUR", LocalDate.of(2026, 2, 28),
    )

    @Test fun namedMonthsAndSpaceThousands() {
        check(
            """
            Hotel Alpenblick
            Fattura
            12 marzo 2026
            Totale 1 234,50
            IVA 10%
            """, 123450, "EUR", LocalDate.of(2026, 3, 12),
        )
    }
}
