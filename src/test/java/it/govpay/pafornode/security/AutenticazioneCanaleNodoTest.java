package it.govpay.pafornode.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import it.govpay.common.auth.spi.AuthType;

class AutenticazioneCanaleNodoTest {

	@Test
	void senzaFlagSulNodoSonoAmmessiSoloIMetodiDaIntermediario() {
		AutenticazioneCanaleNodo policy = new AutenticazioneCanaleNodo(false);

		assertThat(policy.isBasicAbilitato()).isFalse();
		assertThat(policy.metodoAmmesso(AuthType.SSL)).isTrue();
		assertThat(policy.metodoAmmesso(AuthType.SSL_HEADER)).isTrue();
		assertThat(policy.metodoAmmesso(AuthType.HEADER)).isTrue();
		assertThat(policy.metodoAmmesso(AuthType.BASIC)).isFalse();
		assertThat(policy.metodoAmmesso(AuthType.LDAP)).isFalse();
	}

	@Test
	void conIlFlagEAmmessoBasicMaNonLdap() {
		AutenticazioneCanaleNodo policy = new AutenticazioneCanaleNodo(true);

		assertThat(policy.isBasicAbilitato()).isTrue();
		assertThat(policy.metodoAmmesso(AuthType.BASIC)).isTrue();
		assertThat(policy.metodoAmmesso(AuthType.LDAP)).isFalse();
		assertThat(policy.metodoAmmesso(AuthType.SSL)).isTrue();
		assertThat(policy.metodoAmmesso(AuthType.HEADER)).isTrue();
	}
}
