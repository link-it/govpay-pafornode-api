package it.govpay.pafornode.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import it.govpay.common.auth.spi.AuthType;

/**
 * Quali metodi di autenticazione sono ammessi sul canale Nodo ({@code /ws}).
 *
 * <p>In produzione solo i metodi da intermediario: SSL, SSL_HEADER, HEADER. BASIC e LDAP
 * autenticano un'utenza della tabella {@code utenze} e sono del canale interno.
 *
 * <p>Con {@code govpay.pafornode.nodo.basic.enabled=true}, pensato solo per simulazione,
 * sviluppo e collaudo, sul canale Nodo e' ammesso anche BASIC: username e' il {@code
 * principal} dell'intermediario, la password e' nella colonna {@code intermediari.password}
 * (hash SHA-512 crypt, letta da {@link PaForNodePrincipalLoader}), e restano validi i controlli
 * dell'intermediario ({@code PaForNodeChecks#verificaPrincipalAutenticato}). LDAP resta escluso.
 */
@Component
public class AutenticazioneCanaleNodo {

	private static final Logger LOG = LoggerFactory.getLogger(AutenticazioneCanaleNodo.class);

	private final boolean basicAbilitato;

	public AutenticazioneCanaleNodo(@Value("${govpay.pafornode.nodo.basic.enabled:false}") boolean basicAbilitato) {
		this.basicAbilitato = basicAbilitato;
		if (basicAbilitato) {
			LOG.warn("Autenticazione BASIC abilitata sul canale Nodo (govpay.pafornode.nodo.basic.enabled=true): "
					+ "da usare solo in simulazione, sviluppo o collaudo, mai in produzione.");
		}
	}

	/** {@code true} se il metodo che ha autenticato la richiesta e' ammesso sul canale Nodo. */
	public boolean metodoAmmesso(AuthType authType) {
		if (!PaForNodePrincipalLoader.autenticaUtenzaApplicativa(authType)) {
			return true;
		}
		return basicAbilitato && authType == AuthType.BASIC;
	}

	public boolean isBasicAbilitato() {
		return basicAbilitato;
	}
}
