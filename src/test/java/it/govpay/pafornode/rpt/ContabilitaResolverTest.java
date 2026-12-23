package it.govpay.pafornode.rpt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import it.govpay.common.entity.TipoContabilita;
import it.govpay.common.entity.TipoTributoEntity;
import it.govpay.common.entity.TributoEntity;
import it.govpay.pendenze.entity.VocePendenza;

class ContabilitaResolverTest {

	private VocePendenza voce() {
		VocePendenza voce = new VocePendenza();
		voce.setIdVocePendenza("voce-1");
		return voce;
	}

	@Test
	void componeTransferCategoryDaiCampiDellaVoce() {
		VocePendenza voce = voce();
		voce.setTipoContabilita(TipoContabilita.ALTRO);
		voce.setCodiceContabilita("3321");

		assertThat(ContabilitaResolver.transferCategory(voce, null)).isEqualTo("9/3321");
	}

	@Test
	void componeTransferCategoryDalTributoSeLaVoceNonLiSpecifica() {
		VocePendenza voce = voce();
		TributoEntity tributo = new TributoEntity();
		tributo.setTipoContabilita(TipoContabilita.CAPITOLO);
		tributo.setCodiceContabilita("001");

		assertThat(ContabilitaResolver.transferCategory(voce, tributo)).isEqualTo("0/001");
	}

	/**
	 * Issue #38: i campi dell'entrata del dominio ({@code tributi}) sono la
	 * personalizzazione per il dominio; se mancano vale la contabilita' del tipo entrata
	 * ({@code tipi_tributo}), come nel core ({@code it.govpay.bd.model.Tributo}).
	 */
	@Test
	void componeTransferCategoryDalTipoEntrataSeLEntrataDelDominioNonLaPersonalizza() {
		VocePendenza voce = voce();
		TributoEntity tributo = tributo(null, null, TipoContabilita.ALTRO, "SEGRETERIA");

		assertThat(ContabilitaResolver.transferCategory(voce, tributo)).isEqualTo("9/SEGRETERIA");
	}

	@Test
	void lEntrataDelDominioPrevaleSulTipoEntrata() {
		VocePendenza voce = voce();
		TributoEntity tributo = tributo(TipoContabilita.CAPITOLO, "001", TipoContabilita.ALTRO, "SEGRETERIA");

		assertThat(ContabilitaResolver.transferCategory(voce, tributo)).isEqualTo("0/001");
	}

	/** Come nel core, tipo e codice ricadono sul tipo entrata ciascuno per conto proprio. */
	@Test
	void tipoECodiceRicadonoSulTipoEntrataSeparatamente() {
		VocePendenza voce = voce();

		assertThat(ContabilitaResolver.transferCategory(voce,
				tributo(TipoContabilita.CAPITOLO, null, TipoContabilita.ALTRO, "SEGRETERIA"))).isEqualTo("0/SEGRETERIA");
		assertThat(ContabilitaResolver.transferCategory(voce,
				tributo(null, "001", TipoContabilita.ALTRO, "SEGRETERIA"))).isEqualTo("9/001");
	}

	@Test
	void laVocePrevaleSuEntrataETipoEntrata() {
		VocePendenza voce = voce();
		voce.setTipoContabilita(TipoContabilita.SPECIALE);
		voce.setCodiceContabilita("X1");
		TributoEntity tributo = tributo(TipoContabilita.CAPITOLO, "001", TipoContabilita.ALTRO, "SEGRETERIA");

		assertThat(ContabilitaResolver.transferCategory(voce, tributo))
				.isEqualTo(TipoContabilita.SPECIALE.getCodifica() + "/X1");
	}

	@Test
	void rifiutaSeAncheIlTipoEntrataNonHaContabilita() {
		VocePendenza voce = voce();
		TributoEntity tributo = tributo(null, null, null, null);

		assertThatThrownBy(() -> ContabilitaResolver.transferCategory(voce, tributo))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("voce-1");
	}

	private static TributoEntity tributo(TipoContabilita tipo, String codice, TipoContabilita tipoDelTipoEntrata,
			String codiceDelTipoEntrata) {
		TipoTributoEntity tipoTributo = new TipoTributoEntity();
		tipoTributo.setCodTributo("SEGRETERIA");
		tipoTributo.setTipoContabilita(tipoDelTipoEntrata);
		tipoTributo.setCodContabilita(codiceDelTipoEntrata);
		TributoEntity tributo = new TributoEntity();
		tributo.setTipoContabilita(tipo);
		tributo.setCodiceContabilita(codice);
		tributo.setTipoTributo(tipoTributo);
		return tributo;
	}

	@Test
	void rifiutaSeNessunaFonteRisolveTipoECodice() {
		VocePendenza voce = voce();

		assertThatThrownBy(() -> ContabilitaResolver.transferCategory(voce, null))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("voce-1");
	}

	/**
	 * Entrambi i componenti vanno verificati: con un solo controllo (es. solo {@code tipo})
	 * il risultato sarebbe una stringa incoerente come {@code "9/null"}, non un fallimento.
	 */
	@Test
	void rifiutaSeMancaSoloIlCodiceAncheConTipoPresente() {
		VocePendenza voce = voce();
		voce.setTipoContabilita(TipoContabilita.ALTRO);

		assertThatThrownBy(() -> ContabilitaResolver.transferCategory(voce, null))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("voce-1");
	}

	@Test
	void rifiutaSeMancaSoloIlTipoAncheConCodicePresente() {
		VocePendenza voce = voce();
		voce.setCodiceContabilita("3321");

		assertThatThrownBy(() -> ContabilitaResolver.transferCategory(voce, null))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("voce-1");
	}
}
