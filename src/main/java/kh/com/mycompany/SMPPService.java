package kh.com.mycompany;

import java.io.IOException;
import java.util.Date;

import org.jsmpp.InvalidResponseException;
import org.jsmpp.PDUException;
import org.jsmpp.bean.Alphabet;
import org.jsmpp.bean.BindType;
import org.jsmpp.bean.ESMClass;
import org.jsmpp.bean.GeneralDataCoding;
import org.jsmpp.bean.MessageClass;
import org.jsmpp.bean.NumberingPlanIndicator;
import org.jsmpp.bean.RegisteredDelivery;
import org.jsmpp.bean.SMSCDeliveryReceipt;
import org.jsmpp.bean.TypeOfNumber;
import org.jsmpp.extra.NegativeResponseException;
import org.jsmpp.extra.ResponseTimeoutException;
import org.jsmpp.session.BindParameter;
import org.jsmpp.session.SMPPSession;
import org.jsmpp.session.SubmitSmResult;
import org.jsmpp.util.AbsoluteTimeFormatter;
import org.jsmpp.util.TimeFormatter;

import org.slf4j.Logger;

public class SMPPService {
    private static final TimeFormatter TIME_FORMATTER = new AbsoluteTimeFormatter();
    private SMPPSession session;
    private Logger log;

    public SMPPService(Logger log) {
        this.session = new SMPPSession();
        this.log = log;
    }

    public String bind(String host, int port, String systemId, String password, boolean logReceivedDLR, int sessionTimeoutMilliseconds) throws IOException {
        try {
            this.session.setTransactionTimer(sessionTimeoutMilliseconds);
            String sys_id = session.connectAndBind(host, port, new BindParameter(BindType.BIND_TRX, systemId, password, "cp",
                    TypeOfNumber.UNKNOWN, NumberingPlanIndicator.UNKNOWN, null));
            if (logReceivedDLR)
                session.setMessageReceiverListener(new CustomMessageReceiverHandler(log));
            return sys_id;
        } catch (IOException e) {
            throw e;
        }
    }

    public void sendSubmitSM(String srcAddr, String destAddr, boolean enableDlr)
            throws IllegalArgumentException, PDUException,
            ResponseTimeoutException, InvalidResponseException, NegativeResponseException, IOException {
        SMSCDeliveryReceipt dlr = SMSCDeliveryReceipt.DEFAULT;
        if (enableDlr)
            dlr = SMSCDeliveryReceipt.SUCCESS_FAILURE;

        SubmitSmResult submitSmResult = session.submitShortMessage("CMT",
                TypeOfNumber.INTERNATIONAL, NumberingPlanIndicator.UNKNOWN, srcAddr,
                TypeOfNumber.INTERNATIONAL, NumberingPlanIndicator.UNKNOWN, destAddr,
                new ESMClass(), (byte) 0, (byte) 1, TIME_FORMATTER.format(new Date()), null,
                new RegisteredDelivery(dlr), (byte) 0,
                new GeneralDataCoding(Alphabet.ALPHA_DEFAULT, MessageClass.CLASS1, false), (byte) 0,
                "jSMPP simplify SMPP on Java platform".getBytes());
        String messageId = submitSmResult.getMessageId();
        log.info("Message submitted, message_id is {}", messageId);
    }

    public void unbind() {
        this.session.unbindAndClose();
    }
}