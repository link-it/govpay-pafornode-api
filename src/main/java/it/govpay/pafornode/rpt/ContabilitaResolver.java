package it.govpay.pafornode.rpt;

import it.govpay.common.entity.TipoContabilita;
import it.govpay.common.entity.TipoTributoEntity;
import it.govpay.common.entity.TributoEntity;
import it.govpay.pendenze.entity.VocePendenza;

/**
 * Risoluzione di {@code tipoContabilita}/{@code codiceContabilita} di una {@link VocePendenza},
 * condivisa tra le operazioni paForNode che attivano una RPT. Ciascuno dei due campi si
 * cerca, nell'ordine, sulla voce, sull'entrata del dominio ({@code tributi}) e sul tipo
 * entrata ({@code tipi_tributo}), indipendentemente dall'altro: e' lo stesso meccanismo del
 * legacy, {@code SingoloVersamento#getTipoContabilita(BDConfigWrapper)}/
 * {@code #getCodContabilita(BDConfigWrapper)} per la voce e
 * {@code it.govpay.bd.model.Tributo#getTipoContabilita()}/{@code #getCodContabilita()} per
 * l'entrata, dove i campi di {@code tributi} sono la personalizzazione del dominio e, se
 * vuoti, vale la contabilita' del tipo entrata (issue #38).
 */
public final class ContabilitaResolver {

	private ContabilitaResolver() {
	}

	public record TipoCodice(TipoContabilita tipo, String codice) {
	}

	public static TipoCodice risolvi(VocePendenza voce, TributoEntity tributo) {
		TipoTributoEntity tipoTributo = tributo != null ? tributo.getTipoTributo() : null;
		TipoContabilita tipo = primoNonNullo(voce.getTipoContabilita(),
				tributo != null ? tributo.getTipoContabilita() : null,
				tipoTributo != null ? tipoTributo.getTipoContabilita() : null);
		String codice = primoNonNullo(voce.getCodiceContabilita(),
				tributo != null ? tributo.getCodiceContabilita() : null,
				tipoTributo != null ? tipoTributo.getCodContabilita() : null);
		return new TipoCodice(tipo, codice);
	}

	private static <T> T primoNonNullo(T daVoce, T daEntrataDelDominio, T daTipoEntrata) {
		if (daVoce != null) {
			return daVoce;
		}
		return daEntrataDelDominio != null ? daEntrataDelDominio : daTipoEntrata;
	}

	/**
	 * Come {@link #risolvi}, ma restituisce direttamente la stringa {@code
	 * transferCategory} ({@code tipo/codice}) — richiede ENTRAMBI i componenti: con un solo
	 * componente assente il risultato sarebbe una stringa incoerente (es. {@code "9/null"})
	 * invece di un fallimento esplicito.
	 *
	 * @throws IllegalStateException se {@code tipoContabilita}/{@code codiceContabilita} non
	 *                                sono risolvibili entrambi (voce, entrata del
	 *                                dominio e tipo entrata, se presenti)
	 */
	public static String transferCategory(VocePendenza voce, TributoEntity tributo) {
		TipoCodice contabilita = risolvi(voce, tributo);
		if (contabilita.tipo() == null || contabilita.codice() == null) {
			throw new IllegalStateException("la voce [" + voce.getIdVocePendenza() + "] non ha una classificazione "
					+ "contabile risolvibile (tipoContabilita/codiceContabilita assenti su voce, entrata del dominio e tipo entrata): "
					+ "transferCategory non costruibile.");
		}
		return contabilita.tipo().getCodifica() + "/" + contabilita.codice();
	}
}
