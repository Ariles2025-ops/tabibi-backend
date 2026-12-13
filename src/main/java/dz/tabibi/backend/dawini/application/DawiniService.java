package dz.tabibi.backend.dawini.application;

import dz.tabibi.backend.commun.domain.AccesRefuseException;
import dz.tabibi.backend.commun.domain.TransitionInvalideException;
import dz.tabibi.backend.dawini.domain.BesoinIntrouvableException;
import dz.tabibi.backend.dawini.domain.BesoinInvalideException;
import dz.tabibi.backend.dawini.domain.BesoinMedicament;
import dz.tabibi.backend.dawini.domain.BesoinRepository;
import dz.tabibi.backend.dawini.domain.DemandeBesoin;
import dz.tabibi.backend.dawini.domain.DemandeReponse;
import dz.tabibi.backend.dawini.domain.ReponseInvalideException;
import dz.tabibi.backend.dawini.domain.ReponsePharmacie;
import dz.tabibi.backend.dawini.domain.ReponseRepository;
import dz.tabibi.backend.notifications.domain.Messages;
import dz.tabibi.backend.notifications.domain.Notifieur;
import dz.tabibi.backend.profil.domain.ProfilRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Cas d'usage de Dawini : un patient publie un besoin de medicament dans sa wilaya, les pharmacies de
 * la wilaya le voient (sans l'identite du patient) et y repondent une fois chacune, le patient est
 * prevenu de chaque reponse par le port Notifieur et cloture son besoin quand il est satisfait.
 */
@Service
public class DawiniService {

    private final BesoinRepository besoins;
    private final ReponseRepository reponses;
    private final Notifieur notifieur;

    /** Profils : langue du patient pour sa notification (francais si absent). */
    private ProfilRepository profils;

    @Autowired(required = false)
    public void setProfils(ProfilRepository profils) {
        this.profils = profils;
    }

    public DawiniService(BesoinRepository besoins, ReponseRepository reponses, Notifieur notifieur) {
        this.besoins = besoins;
        this.reponses = reponses;
        this.notifieur = notifieur;
    }

    /**
     * Suppression du compte du patient : ses demandes de medicaments sont supprimees avec les reponses des
     * pharmacies. @return le nombre de demandes supprimees.
     */
    @Transactional
    public int supprimerDemandesDe(UUID patientId) {
        List<BesoinMedicament> siennes = besoins.parPatient(patientId);
        siennes.forEach(b -> {
            reponses.supprimerParBesoin(b.id());
            besoins.supprimer(b.id());
        });
        return siennes.size();
    }

    /**
     * Suppression du compte d'une pharmacie : ses reponses (nom, telephone) disparaissent des demandes des
     * patients. @return le nombre de reponses supprimees.
     */
    @Transactional
    public int supprimerReponsesDe(UUID pharmacieId) {
        return reponses.supprimerParPharmacie(pharmacieId);
    }

    /**
     * Publie un besoin ouvert pour le patient connecte.
     * @throws BesoinInvalideException si le medicament ou la wilaya manque, ou si une donnee est trop longue.
     */
    @Transactional
    public BesoinMedicament publier(UUID patientId, DemandeBesoin demande) {
        return besoins.enregistrer(BesoinMedicament.publier(patientId, demande, Instant.now()));
    }

    /** Besoins du patient, tous statuts, les plus recents d'abord. */
    public List<BesoinMedicament> mesBesoins(UUID patientId) {
        return besoins.parPatient(patientId);
    }

    /**
     * Le patient cloture l'un de ses besoins.
     * @throws BesoinIntrouvableException si le besoin n'existe pas.
     * @throws AccesRefuseException s'il a ete publie par un autre patient.
     * @throws TransitionInvalideException s'il est deja cloture.
     */
    @Transactional
    public BesoinMedicament cloturer(UUID patientId, UUID besoinId) {
        return besoins.enregistrer(chargerPourLePatient(patientId, besoinId).cloturer(Instant.now()));
    }

    /**
     * Besoins ouverts d'une wilaya, pour les pharmacies, les plus recents d'abord.
     * @throws BesoinInvalideException si la wilaya manque.
     */
    public List<BesoinMedicament> besoinsOuverts(String wilayaCode) {
        if (wilayaCode == null || wilayaCode.isBlank()) {
            throw new BesoinInvalideException("La wilaya est obligatoire.");
        }
        return besoins.ouvertsParWilaya(wilayaCode.strip());
    }

    /**
     * Une pharmacie repond a un besoin ouvert (une seule fois) ; le patient est prevenu, sans detail.
     * @throws BesoinIntrouvableException si le besoin n'existe pas.
     * @throws TransitionInvalideException s'il est cloture ou si cette pharmacie a deja repondu.
     * @throws ReponseInvalideException si la reponse est incomplete ou incoherente.
     */
    @Transactional
    public ReponsePharmacie repondre(UUID pharmacieId, UUID besoinId, DemandeReponse demande) {
        BesoinMedicament besoin = charger(besoinId);
        if (!besoin.estOuvert()) {
            throw new TransitionInvalideException("Cette demande est clôturée : elle n'accepte plus de réponse.");
        }
        if (reponses.parBesoinEtPharmacie(besoinId, pharmacieId).isPresent()) {
            throw new TransitionInvalideException("Votre pharmacie a déjà répondu à cette demande.");
        }
        ReponsePharmacie reponse = reponses.enregistrer(
                ReponsePharmacie.repondre(besoin.id(), pharmacieId, demande, Instant.now()));
        String langue = Messages.langueDe(profils, besoin.patientId());
        notifieur.notifier(besoin.patientId(), Messages.reponsePharmacieSujet(langue),
                Messages.reponsePharmacieMessage(langue), "/dawini/" + besoin.id());
        return reponse;
    }

    /**
     * Reponses a un besoin, pour le patient qui l'a publie, les plus anciennes d'abord.
     * @throws BesoinIntrouvableException si le besoin n'existe pas.
     * @throws AccesRefuseException s'il a ete publie par un autre patient.
     */
    public List<ReponsePharmacie> reponsesPourPatient(UUID patientId, UUID besoinId) {
        return reponses.parBesoin(chargerPourLePatient(patientId, besoinId).id());
    }

    /**
     * Reponses a un besoin, pour une pharmacie, les plus anciennes d'abord.
     * @throws BesoinIntrouvableException si le besoin n'existe pas.
     */
    public List<ReponsePharmacie> reponsesPourPharmacie(UUID besoinId) {
        return reponses.parBesoin(charger(besoinId).id());
    }

    /** Nombre de reponses recues par un besoin. */
    public long nombreReponses(UUID besoinId) {
        return reponses.compterParBesoin(besoinId);
    }

    private BesoinMedicament charger(UUID besoinId) {
        return besoins.parId(besoinId).orElseThrow(() -> new BesoinIntrouvableException(besoinId));
    }

    private BesoinMedicament chargerPourLePatient(UUID patientId, UUID besoinId) {
        BesoinMedicament besoin = charger(besoinId);
        if (!besoin.estDe(patientId)) {
            throw new AccesRefuseException("Cette demande ne vous appartient pas.");
        }
        return besoin;
    }

    /** Vrai si cette pharmacie a deja repondu a ce besoin. */
    public boolean aRepondu(UUID besoinId, UUID pharmacieId) {
        return reponses.parBesoinEtPharmacie(besoinId, pharmacieId).isPresent();
    }
}
