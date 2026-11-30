package dz.tabibi.keycloak;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LimitesSmsTest {

    @Test
    void lesNumerosDuRobotSontDansLaMemeTranche() {
        // Incident du 24/11/2026 : un numéro différent à chaque demande, tous en 0559 4x xx xx.
        assertEquals(PhoneOtpAuthenticator.block("+213559448470"), PhoneOtpAuthenticator.block("+213559415126"));
        assertEquals(PhoneOtpAuthenticator.block("+213559448470"), PhoneOtpAuthenticator.block("+213559499592"));
    }

    @Test
    void deuxOperateursNePartagentPasLaMemeTranche() {
        assertNotEquals(PhoneOtpAuthenticator.block("+213559448470"), PhoneOtpAuthenticator.block("+213770448470"));
        assertNotEquals(PhoneOtpAuthenticator.block("+213559448470"), PhoneOtpAuthenticator.block("+213551991948"));
    }

    @Test
    void leJournalNeGardePasLeNumeroEntier() {
        assertEquals("+21355944xxxx", PhoneOtpAuthenticator.masked("+213559448470"));
    }

    @Test
    void leRobotNePeutPlusEnvoyer86SmsEnUneNuit() {
        assertTrue(PhoneOtpAuthenticator.MAX_PER_BLOCK_DAY <= 15);
        assertTrue(PhoneOtpAuthenticator.MAX_PER_IP_DAY <= 10);
        assertTrue(PhoneOtpAuthenticator.MAX_PER_IP_HOUR < 20);
    }

    @Test
    void uneLimiteAbsenteOuFausseGardeLaValeurParDefaut() {
        assertEquals(40, PhoneOtpAuthenticator.limit("TABIBI_VARIABLE_QUI_N_EXISTE_PAS", 40));
    }
}
