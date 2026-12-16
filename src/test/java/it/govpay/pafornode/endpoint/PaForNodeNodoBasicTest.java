package it.govpay.pafornode.endpoint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import it.govpay.common.auth.GovpayPasswordEncoder;
import it.govpay.common.entity.ApplicazioneEntity;
import it.govpay.common.entity.DominioEntity;
import it.govpay.common.entity.IntermediarioEntity;
import it.govpay.common.entity.StazioneEntity;
import it.govpay.common.entity.TipoContabilita;
import it.govpay.common.repository.ApplicazioneRepository;
import it.govpay.common.repository.DominioRepository;
import it.govpay.common.repository.IntermediarioRepository;
import it.govpay.common.repository.StazioneRepository;
import it.govpay.common.utils.IuvUtils;
import it.govpay.common.utils.IuvUtils.IdentificativiPagamento;
import it.govpay.pafornode.PosizioniDiTest;
import it.govpay.pafornode.gde.PaForNodeGdeService;
import it.govpay.pafornode.security.UtenzaEntity;
import it.govpay.pafornode.security.UtenzaRepository;
import it.govpay.pendenze.comando.DatiPosizioneDebitoria;
import it.govpay.pendenze.entity.Debitore;
import it.govpay.pendenze.entity.OpzionePagamento;
import it.govpay.pendenze.entity.PosizioneDebitoria;
import it.govpay.pendenze.entity.VocePendenza;
import it.govpay.pendenze.model.StatoPendenza;
import it.govpay.pendenze.model.StatoVocePendenza;
import it.govpay.pendenze.model.TipoSoggetto;
import it.govpay.pendenze.model.TipologiaOpzionePagamento;
import it.govpay.pendenze.service.PosizioneDebitoriaService;

/**
 * BASIC sul canale Nodo ({@code /ws}) per simulazione, sviluppo e collaudo, con
 * {@code govpay.pafornode.nodo.basic.enabled=true}: username e' il principal
 * dell'intermediario, la password e' in {@code intermediari.password}, e il confronto
 * principal/intermediario resta attivo. Il caso con il flag spento (BASIC rifiutato su
 * {@code /ws}) e' in {@link PaForNodeInternalChannelTest}.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestPropertySource(properties = "govpay.pafornode.nodo.basic.enabled=true")
class PaForNodeNodoBasicTest {

	private static final String COD_DOMINIO = "33344455566";
	private static final String COD_INTERMEDIARIO = "BROKER-NODO-BASIC-TEST";
	private static final String COD_STAZIONE = "STAZIONE-NODO-BASIC-TEST";
	private static final String PRINCIPAL_INTERMEDIARIO = "intermediario-simulatore";
	private static final String PASSWORD_INTERMEDIARIO = "password-simulatore";

	@LocalServerPort
	private int port;

	private final RestTemplate restTemplate = new RestTemplate();

	@Autowired
	private DominioRepository dominioRepository;

	@Autowired
	private IntermediarioRepository intermediarioRepository;

	@Autowired
	private StazioneRepository stazioneRepository;

	@Autowired
	private ApplicazioneRepository applicazioneRepository;

	@Autowired
	private UtenzaRepository utenzaRepository;

	@Autowired
	private GovpayPasswordEncoder passwordEncoder;

	@Autowired
	private PosizioneDebitoriaService posizioneDebitoriaService;

	@MockitoBean
	private PaForNodeGdeService paForNodeGdeService;

	private Long idDominio;
	private Long idApplicazione;

	@BeforeEach
	void creaAnagrafiche() {
		DominioEntity dominio = dominioRepository.save(DominioEntity.builder()
				.codDominio(COD_DOMINIO)
				.ragioneSociale("Comune di Test (Nodo BASIC)")
				.abilitato(true)
				.intermediato(false)
				.scaricaFr(false)
				.auxDigit(1)
				.build());
		idDominio = dominio.getId();

		IntermediarioEntity intermediario = intermediarioRepository.save(IntermediarioEntity.builder()
				.codIntermediario(COD_INTERMEDIARIO)
				.denominazione("Intermediario di test")
				.principal(PRINCIPAL_INTERMEDIARIO)
				.abilitato(true)
				.password(passwordEncoder.encode(PASSWORD_INTERMEDIARIO))
				.build());

		StazioneEntity stazione = stazioneRepository.save(StazioneEntity.builder()
				.codStazione(COD_STAZIONE)
				.abilitato(true)
				.applicationCode(1)
				.intermediario(intermediario)
				.build());
		dominio.setStazione(stazione);
		dominioRepository.save(dominio);

		// Applicazione proprietaria delle pendenze di test, con un'utenza sua.
		UtenzaEntity utenzaApplicazione = utenza("app-nodo-basic-test", "password-app");
		idApplicazione = applicazioneRepository.save(ApplicazioneEntity.builder()
				.codApplicazione("APP-TEST-NODO-BASIC")
				.autoIuv(true)
				.firmaRicevuta("N")
				.trusted(true)
				.idUtenza(utenzaApplicazione.getId())
				.build()).getId();
	}

	@AfterEach
	void pulisci() {
		dominioRepository.deleteAll();
		stazioneRepository.deleteAll();
		intermediarioRepository.deleteAll();
		applicazioneRepository.deleteAll();
		utenzaRepository.deleteAll();
	}

	private UtenzaEntity utenza(String principal, String password) {
		UtenzaEntity utenza = new UtenzaEntity();
		utenza.setPrincipal(principal);
		utenza.setPrincipalOriginale(principal);
		utenza.setAbilitato(true);
		utenza.setAutorizzazioneDominiStar(false);
		utenza.setPassword(passwordEncoder.encode(password));
		return utenzaRepository.save(utenza);
	}

	@Test
	void paGetPaymentSulNodoConBasicDellIntermediario() {
		IdentificativiPagamento identificativi = creaPendenza("doc-nodo-basic-1", 16.00);

		ResponseEntity<String> risposta = invia("/ws", "paGetPayment",
				envelopeGetPayment(identificativi.numeroAvviso()), PRINCIPAL_INTERMEDIARIO, PASSWORD_INTERMEDIARIO);

		assertThat(risposta.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(risposta.getBody()).contains("<outcome>OK</outcome>");
	}

	@Test
	void paSendRTSulNodoConBasicDellIntermediario() {
		String iuv = IuvUtils.genera(1, "", null, null, System.nanoTime() % 1_000_000_000_000_00L).iuv();

		ResponseEntity<String> risposta = invia("/ws", "paSendRT", envelopeSendRT("receipt-" + iuv, iuv),
				PRINCIPAL_INTERMEDIARIO, PASSWORD_INTERMEDIARIO);

		assertThat(risposta.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(risposta.getBody()).contains("<outcome>OK</outcome>");
	}

	/** BASIC sul Nodo non salta il confronto con l'intermediario dichiarato in idBrokerPA. */
	@Test
	void basicSulNodoDiUnAltroIntermediarioVieneRifiutato() {
		intermediarioRepository.save(IntermediarioEntity.builder()
				.codIntermediario("ALTRO-BROKER")
				.denominazione("Altro intermediario")
				.principal("altro-intermediario")
				.abilitato(true)
				.password(passwordEncoder.encode("altra-password"))
				.build());
		IdentificativiPagamento identificativi = creaPendenza("doc-nodo-basic-2", 16.00);

		ResponseEntity<String> risposta = invia("/ws", "paGetPayment",
				envelopeGetPayment(identificativi.numeroAvviso()), "altro-intermediario", "altra-password");

		assertThat(risposta.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(risposta.getBody()).contains("<outcome>KO</outcome>", "<faultCode>PAA_SYSTEM_ERROR</faultCode>",
				"non valido per l'intermediario");
	}

	@Test
	void basicSulNodoConPasswordErrataVieneRifiutata() {
		IdentificativiPagamento identificativi = creaPendenza("doc-nodo-basic-3", 16.00);

		assertThatThrownBy(() -> invia("/ws", "paGetPayment", envelopeGetPayment(identificativi.numeroAvviso()),
				PRINCIPAL_INTERMEDIARIO, "password-sbagliata"))
				.isInstanceOf(HttpClientErrorException.Unauthorized.class);
	}

	/** Le credenziali dell'intermediario non valgono sul canale interno, che autentica le utenze. */
	@Test
	void leCredenzialiDellIntermediarioNonValgonoSulCanaleInterno() {
		String iuv = IuvUtils.genera(1, "", null, null, System.nanoTime() % 1_000_000_000_000_00L).iuv();

		assertThatThrownBy(() -> invia("/internal/PagamentiTelematiciCCPservice", "paSendRT",
				envelopeSendRT("receipt-" + iuv, iuv), PRINCIPAL_INTERMEDIARIO, PASSWORD_INTERMEDIARIO))
				.isInstanceOf(HttpClientErrorException.Unauthorized.class);
	}

	/** Sul Nodo conta solo intermediari.password: un'utenza con lo stesso principal non vale. */
	@Test
	void unUtenzaConLoStessoPrincipalDellIntermediarioNonValeSulNodo() {
		utenza(PRINCIPAL_INTERMEDIARIO, "password-della-utenza");
		IdentificativiPagamento identificativi = creaPendenza("doc-nodo-basic-4", 16.00);

		assertThatThrownBy(() -> invia("/ws", "paGetPayment", envelopeGetPayment(identificativi.numeroAvviso()),
				PRINCIPAL_INTERMEDIARIO, "password-della-utenza"))
				.isInstanceOf(HttpClientErrorException.Unauthorized.class);
	}

	@Test
	void unIntermediarioSenzaPasswordNonSiAutenticaInBasic() {
		intermediarioRepository.save(IntermediarioEntity.builder()
				.codIntermediario("BROKER-SENZA-PASSWORD")
				.denominazione("Intermediario senza password")
				.principal("intermediario-senza-password")
				.abilitato(true)
				.build());
		IdentificativiPagamento identificativi = creaPendenza("doc-nodo-basic-5", 16.00);

		assertThatThrownBy(() -> invia("/ws", "paGetPayment", envelopeGetPayment(identificativi.numeroAvviso()),
				"intermediario-senza-password", "qualunque"))
				.isInstanceOf(HttpClientErrorException.Unauthorized.class);
	}

	private ResponseEntity<String> invia(String path, String soapAction, String body, String username,
			String password) {
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.TEXT_XML);
		headers.add("SOAPAction", soapAction);
		headers.setBasicAuth(username, password);
		return restTemplate.postForEntity("http://localhost:" + port + path, new HttpEntity<>(body, headers),
				String.class);
	}

	private IdentificativiPagamento creaPendenza(String codDocumento, double importo) {
		IdentificativiPagamento identificativi = IuvUtils.genera(1, "", null, null,
				System.nanoTime() % 1_000_000_000_000_00L);

		PosizioneDebitoria posizione = new PosizioneDebitoria();
		posizione.setIdApplicazione(idApplicazione);
		posizione.setCodDocumento(codDocumento);
		posizione.setIdDominio(idDominio);
		posizione.setDescrizione("Descrizione della posizione di test");

		Debitore soggetto = new Debitore();
		soggetto.setTipo(TipoSoggetto.F);
		soggetto.setIdentificativo("RSSMRA80A01H501U");
		soggetto.setAnagrafica("Mario Rossi");
		PosizioniDiTest.aggiungiDebitore(posizione, soggetto);

		OpzionePagamento opzione = new OpzionePagamento();
		opzione.setTipologia(TipologiaOpzionePagamento.SOLUZIONE_UNICA);
		PosizioniDiTest.aggiungiOpzione(posizione, opzione);

		it.govpay.pendenze.entity.Pendenza pendenza = new it.govpay.pendenze.entity.Pendenza();
		pendenza.setIdApplicazione(idApplicazione);
		pendenza.setIdPendenza("pend-" + codDocumento);
		pendenza.setIdTipoPendenza(1L);
		pendenza.setIdTipoVersamento(1L);
		pendenza.setImporto(importo);
		pendenza.setNumeroAvviso(identificativi.numeroAvviso());
		pendenza.setIuv(identificativi.iuv());
		pendenza.setSrcIuv(identificativi.iuv());
		pendenza.setDebitoreIdentificativo("RSSMRA80A01H501U");
		pendenza.setDebitoreAnagrafica("Mario Rossi");
		pendenza.setSrcDebitoreIdentificativo("RSSMRA80A01H501U");
		pendenza.setStato(StatoPendenza.NON_ESEGUITO);
		opzione.addPendenza(pendenza);

		VocePendenza voce = new VocePendenza();
		voce.setIdVocePendenza("voce-" + codDocumento);
		voce.setImporto(importo);
		voce.setDescrizione("test");
		voce.setIndice(1);
		voce.setStato(StatoVocePendenza.NON_ESEGUITO);
		voce.setIdTributo(1L);
		voce.setTipoContabilita(TipoContabilita.CAPITOLO);
		voce.setCodiceContabilita("001");
		pendenza.addVocePendenza(voce);

		posizioneDebitoriaService.crea(DatiPosizioneDebitoria.da(posizione));
		return identificativi;
	}

	private String envelopeGetPayment(String noticeNumber) {
		return """
				<?xml version="1.0" encoding="UTF-8"?>
				<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
				                  xmlns:pafn="http://pagopa-api.pagopa.gov.it/pa/paForNode.xsd">
				  <soapenv:Body>
				    <pafn:paGetPaymentReq>
				      <idPA>%s</idPA>
				      <idBrokerPA>%s</idBrokerPA>
				      <idStation>%s</idStation>
				      <qrCode>
				        <fiscalCode>%s</fiscalCode>
				        <noticeNumber>%s</noticeNumber>
				      </qrCode>
				    </pafn:paGetPaymentReq>
				  </soapenv:Body>
				</soapenv:Envelope>
				""".formatted(COD_DOMINIO, COD_INTERMEDIARIO, COD_STAZIONE, COD_DOMINIO, noticeNumber);
	}

	private String envelopeSendRT(String receiptId, String creditorReferenceId) {
		return """
				<?xml version="1.0" encoding="UTF-8"?>
				<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
				                  xmlns:pafn="http://pagopa-api.pagopa.gov.it/pa/paForNode.xsd">
				  <soapenv:Body>
				    <pafn:paSendRTReq>
				      <idPA>%s</idPA>
				      <idBrokerPA>%s</idBrokerPA>
				      <idStation>%s</idStation>
				      <receipt>
				        <receiptId>%s</receiptId>
				        <noticeNumber>300000000000000001</noticeNumber>
				        <fiscalCode>%s</fiscalCode>
				        <outcome>OK</outcome>
				        <creditorReferenceId>%s</creditorReferenceId>
				        <paymentAmount>16.00</paymentAmount>
				        <description>test</description>
				        <companyName>Comune di Test</companyName>
				        <officeName>ufficio</officeName>
				        <idPSP>ID-PSP</idPSP>
				        <pspFiscalCode>00000000000</pspFiscalCode>
				        <PSPCompanyName>Psp Test</PSPCompanyName>
				        <idChannel>ID-CH</idChannel>
				        <paymentMethod>creditCard</paymentMethod>
				        <fee>0.00</fee>
				        <paymentDateTime>2026-11-04T10:00:00</paymentDateTime>
				        <transferList>
				          <transfer>
				            <idTransfer>1</idTransfer>
				            <transferAmount>16.00</transferAmount>
				            <fiscalCodePA>%s</fiscalCodePA>
				            <IBAN>IT00000000000000000000000</IBAN>
				          </transfer>
				        </transferList>
				      </receipt>
				    </pafn:paSendRTReq>
				  </soapenv:Body>
				</soapenv:Envelope>
				""".formatted(COD_DOMINIO, COD_INTERMEDIARIO, COD_STAZIONE, receiptId, COD_DOMINIO,
				creditorReferenceId, COD_DOMINIO);
	}
}
