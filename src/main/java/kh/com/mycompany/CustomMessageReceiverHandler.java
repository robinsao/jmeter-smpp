package kh.com.mycompany;

import org.jsmpp.PDUStringException;
import org.jsmpp.bean.AlertNotification;
import org.jsmpp.bean.DataSm;
import org.jsmpp.session.DataSmResult;
import org.jsmpp.bean.DeliverSm;
import org.jsmpp.bean.DeliveryReceipt;
import org.jsmpp.bean.MessageType;
import org.jsmpp.bean.OptionalParameter;
import org.jsmpp.extra.ProcessRequestException;
import org.jsmpp.session.MessageReceiverListener;
import org.jsmpp.session.Session;
import org.jsmpp.util.InvalidDeliveryReceiptException;
import org.jsmpp.util.MessageId;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;

public class CustomMessageReceiverHandler implements MessageReceiverListener {

    private final Logger log;
    private final boolean logReceivedDLR;

    public CustomMessageReceiverHandler(Logger log) {
        this(log, true);
    }

    public CustomMessageReceiverHandler(Logger log, boolean logReceivedDLR) {
        this.log = log;
        this.logReceivedDLR = logReceivedDLR;
    }

    @Override
    public void onAcceptDeliverSm(DeliverSm deliverSm)
            throws ProcessRequestException {

        log.info("Received deliver_sm from {} to {}",
                deliverSm.getSourceAddr(), deliverSm.getDestAddress());

        if (handleDeliveryReceiptTlvs(deliverSm)) {
            return;
        }

        if (MessageType.SMSC_DEL_RECEIPT.containedIn(deliverSm.getEsmClass())) {
            try {
                DeliveryReceipt receipt =
                        deliverSm.getShortMessageAsDeliveryReceipt();

                handleDeliveryReceipt(receipt.getId(), receipt.toString());

            } catch (InvalidDeliveryReceiptException e) {
                log.error("Failed to parse DeliverSm DLR: ", e);
            }
        } else {
            // Handle MO message
            handleIncomingMessage(deliverSm);
        }
    }

    private boolean handleDeliveryReceiptTlvs(DeliverSm deliverSm) {
        String messageId = null;
        String messageState = null;

        for (OptionalParameter param : deliverSm.getOptionalParameters()) {
            if (param instanceof OptionalParameter.Receipted_message_id) {
                messageId = ((OptionalParameter.Receipted_message_id) param).getValueAsString();
            } else if (param instanceof OptionalParameter.Message_state) {
                messageState = param.toString();
            }
        }

        if (messageId != null || messageState != null) {
            handleDeliveryReceipt(messageId, "state=" + messageState);
            return true;
        }
        return false;
    }

    @Override
    public DataSmResult onAcceptDataSm(DataSm dataSm, Session source)
            throws ProcessRequestException {

        log.info("Received DataSm from {} to {}",
                dataSm.getSourceAddr(),
                dataSm.getDestAddress());

        String messageId = null;
        String messageState = null;

        for (OptionalParameter param : dataSm.getOptionalParameters()) {

            if (param instanceof OptionalParameter.Receipted_message_id) {
                messageId = ((OptionalParameter.Receipted_message_id) param).getValueAsString();

            } else if (param instanceof OptionalParameter.Message_state) {
                messageState = ((OptionalParameter.Message_state) param).toString();
            }
        }

        if (messageId != null || messageState != null) {
            handleDeliveryReceipt(messageId, "state=" + messageState);
        } else {
            log.warn("DataSm received without recognizable DLR TLVs");
        }
        
        try{
            return new DataSmResult(new MessageId(messageId), new OptionalParameter[] {});
        } catch (PDUStringException e) {
            log.error("PDUStringException: ", e);
            return null;
        }
    }

    @Override
    public void onAcceptAlertNotification(AlertNotification alertNotification) {
        log.info("Receiving alert for {} from {}",
                alertNotification.getSourceAddr(),
                alertNotification.getEsmeAddr());
    }

    private void handleDeliveryReceipt(String messageId, String details) {

        if (messageId == null) {
            log.warn("DLR received without message ID: {}", details);
            return;
        }

        if (logReceivedDLR) {
            log.info("Received DLR: messageId={}, details={}", messageId, details);
        }
    }

    private void handleIncomingMessage(DeliverSm deliverSm) {
        String message = new String(
                deliverSm.getShortMessage(),
                StandardCharsets.UTF_8
        );

        log.info("Receiving MO message from {}: {}",
                deliverSm.getSourceAddr(), message);
    }
}
