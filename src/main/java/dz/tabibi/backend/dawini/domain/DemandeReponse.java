package dz.tabibi.backend.dawini.domain;

/**
 * Ce qu'une pharmacie declare en repondant a un besoin : son nom, la disponibilite du medicament et,
 * facultativement, un prix en dinars et un commentaire. La validation se fait a la reponse
 * ({@link ReponsePharmacie#repondre}).
 */
public record DemandeReponse(
        String nomPharmacie,
        Boolean disponible,
        Integer prixDa,
        String commentaire,
        String telephonePharmacie
) {
    /** Sans telephone (le controleur le lit dans le profil de la pharmacie). */
    public DemandeReponse(String nomPharmacie, Boolean disponible, Integer prixDa, String commentaire) {
        this(nomPharmacie, disponible, prixDa, commentaire, null);
    }
}
