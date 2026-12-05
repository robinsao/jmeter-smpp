package kh.com.mycompany;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.jsmpp.InvalidResponseException;
import org.jsmpp.PDUException;
import org.jsmpp.bean.Alphabet;
import org.jsmpp.bean.BindType;
import org.jsmpp.bean.DataCoding;
import org.jsmpp.bean.ESMClass;
import org.jsmpp.bean.GeneralDataCoding;
import org.jsmpp.bean.NumberingPlanIndicator;
import org.jsmpp.bean.RegisteredDelivery;
import org.jsmpp.bean.SMSCDeliveryReceipt;
import org.jsmpp.bean.TypeOfNumber;
import org.jsmpp.extra.NegativeResponseException;
import org.jsmpp.extra.ResponseTimeoutException;
import org.jsmpp.session.BindParameter;
import org.jsmpp.session.SMPPSession;
import org.jsmpp.session.SubmitSmResult;

import org.slf4j.Logger;

public class SMPPService {
    private static final int SMS_MAX_BYTES = 140;
    private static final int CONCAT_UDH_BYTES = 6;
    private static final int CONCAT_PAYLOAD_BYTES = SMS_MAX_BYTES - CONCAT_UDH_BYTES;
    private static final int UDHI_FLAG = 0x40;
    private static final AtomicInteger UDH_REFERENCE = new AtomicInteger();
    private SMPPSession session;
    private Logger log;

    public SMPPService(Logger log) {
        this.session = new SMPPSession();
        this.log = log;
    }

    public String bind(String host, int port, String systemId, String password, boolean logReceivedDLR, int sessionTimeoutMilliseconds) throws IOException {
        try {
            this.session.setTransactionTimer(sessionTimeoutMilliseconds);
            this.session.setMessageReceiverListener(new CustomMessageReceiverHandler(log, logReceivedDLR));
            String sys_id = session.connectAndBind(host, port, new BindParameter(BindType.BIND_TRX, systemId, password, "cp",
                    TypeOfNumber.UNKNOWN, NumberingPlanIndicator.UNKNOWN, null));
            log.info("Bound SMPP session as {}; inbound deliver_sm listener active, DLR logging enabled={}",
                    sys_id, logReceivedDLR);
            return sys_id;
        } catch (IOException e) {
            throw e;
        }
    }

    public void sendSubmitSM(String srcAddr, String destAddr, boolean enableDlr, String content, int dataCodingScheme)
            throws IllegalArgumentException, PDUException,
            ResponseTimeoutException, InvalidResponseException, NegativeResponseException, IOException {
        SMSCDeliveryReceipt dlr = SMSCDeliveryReceipt.DEFAULT;
        if (enableDlr)
            dlr = SMSCDeliveryReceipt.SUCCESS_FAILURE;
        log.info("Submitting SMS to {}; DLR requested={}", destAddr, enableDlr);
        byte[] messageBytes;
        DataCoding dataCoding;
        switch (dataCodingScheme) {
            case 0:
                dataCoding = new GeneralDataCoding(Alphabet.ALPHA_DEFAULT);
                messageBytes = content.getBytes(StandardCharsets.ISO_8859_1);
                break;

            case 8:
                dataCoding = new GeneralDataCoding(Alphabet.ALPHA_UCS2);
                messageBytes = content.getBytes(StandardCharsets.UTF_16BE);
                break;

            default:
                throw new IllegalArgumentException("Unsupported DCS: " + dataCodingScheme);
        }

        if (messageBytes.length <= SMS_MAX_BYTES) {
            submitSegment(srcAddr, destAddr, dlr, dataCoding, messageBytes, new ESMClass());
            return;
        }

        List<byte[]> parts = splitMessage(messageBytes, dataCodingScheme == 8);
        if (parts.size() > 255) {
            throw new IllegalArgumentException("Message is too long: UDH supports at most 255 parts");
        }

        int reference = UDH_REFERENCE.getAndIncrement() & 0xff;
        for (int i = 0; i < parts.size(); i++) {
            byte[] part = withConcatenationUdh(parts.get(i), reference, parts.size(), i + 1);
            submitSegment(srcAddr, destAddr, dlr, dataCoding, part, new ESMClass((byte) UDHI_FLAG));
        }
    }

    private void submitSegment(String srcAddr, String destAddr, SMSCDeliveryReceipt dlr,
            DataCoding dataCoding, byte[] messageBytes, ESMClass esmClass)
            throws IllegalArgumentException, PDUException, ResponseTimeoutException,
            InvalidResponseException, NegativeResponseException, IOException {
        SubmitSmResult submitSmResult = session.submitShortMessage("",
                getSourceAddressTon(srcAddr), NumberingPlanIndicator.UNKNOWN, srcAddr,
                TypeOfNumber.INTERNATIONAL, NumberingPlanIndicator.ISDN, destAddr,
                esmClass, (byte) 0, (byte) 1, null, null,
                new RegisteredDelivery(dlr), (byte) 0,
                dataCoding, (byte) 0,
                messageBytes);
        String messageId = submitSmResult.getMessageId();
        log.info("Message submitted, message_id is {}", messageId);
    }

    private static TypeOfNumber getSourceAddressTon(String srcAddr) {
        if (srcAddr == null || srcAddr.isEmpty()) {
            return TypeOfNumber.UNKNOWN;
        }
        return srcAddr.matches("\\+?[0-9]+")
                ? TypeOfNumber.INTERNATIONAL
                : TypeOfNumber.ALPHANUMERIC;
    }

    private static List<byte[]> splitMessage(byte[] messageBytes, boolean ucs2) {
        List<byte[]> parts = new ArrayList<>();
        int offset = 0;
        while (offset < messageBytes.length) {
            int end = Math.min(offset + CONCAT_PAYLOAD_BYTES, messageBytes.length);
            if (ucs2 && end < messageBytes.length && splitsSurrogatePair(messageBytes, end)) {
                end -= 2;
            }

            byte[] part = new byte[end - offset];
            System.arraycopy(messageBytes, offset, part, 0, part.length);
            parts.add(part);
            offset = end;
        }
        return parts;
    }

    private static boolean splitsSurrogatePair(byte[] messageBytes, int boundary) {
        if (boundary < 2 || boundary + 1 >= messageBytes.length) {
            return false;
        }
        char beforeBoundary = (char) (((messageBytes[boundary - 2] & 0xff) << 8)
                | (messageBytes[boundary - 1] & 0xff));
        char afterBoundary = (char) (((messageBytes[boundary] & 0xff) << 8)
                | (messageBytes[boundary + 1] & 0xff));
        return Character.isHighSurrogate(beforeBoundary) && Character.isLowSurrogate(afterBoundary);
    }

    private static byte[] withConcatenationUdh(byte[] part, int reference, int totalParts, int sequence) {
        byte[] message = new byte[CONCAT_UDH_BYTES + part.length];
        message[0] = 0x05; // UDH length: five bytes follow
        message[1] = 0x00; // 8-bit concatenation reference IE
        message[2] = 0x03; // IE data length
        message[3] = (byte) reference;
        message[4] = (byte) totalParts;
        message[5] = (byte) sequence;
        System.arraycopy(part, 0, message, CONCAT_UDH_BYTES, part.length);
        return message;
    }

    public void unbind() {
        this.session.unbindAndClose();
    }
}
