package kh.com.mycompany;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Manual end-to-end check for submitting an SMS and listening for its DLR
 * without JMeter's sampler lifecycle.
 *
 * Set SMPP_PASSWORD in the environment, then pass:
 * host port systemId sourceAddr destAddr dcs sessionCount messagesPerSession
 * delayBetweenMessagesMs waitSeconds "message"
 */
public final class SMPPServiceManualClient {
    private SMPPServiceManualClient() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 11) {
            throw new IllegalArgumentException("Usage: SMPPServiceManualClient "
                    + "<host> <port> <systemId> <sourceAddr> <destAddr> <dcs> "
                    + "<sessionCount> <messagesPerSession> <delayBetweenMessagesMs> "
                    + "<waitSeconds> <message>; set password in SMPP_PASSWORD");
        }

        String password = System.getenv("SMPP_PASSWORD");
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("SMPP_PASSWORD environment variable is required");
        }

        String host = args[0];
        int port = Integer.parseInt(args[1]);
        String systemId = args[2];
        String sourceAddr = args[3];
        String destAddr = args[4];
        int dataCodingScheme = Integer.parseInt(args[5]);
        int sessionCount = Integer.parseInt(args[6]);
        int messagesPerSession = Integer.parseInt(args[7]);
        long delayBetweenMessagesMs = Long.parseLong(args[8]);
        int waitSeconds = Integer.parseInt(args[9]);
        String content = args[10];
        if (sessionCount < 1 || messagesPerSession < 1 || delayBetweenMessagesMs < 0 || waitSeconds < 0) {
            throw new IllegalArgumentException("sessionCount and messagesPerSession must be positive; "
                    + "delayBetweenMessagesMs and waitSeconds must not be negative");
        }

        List<SMPPService> services = new ArrayList<>();
        ExecutorService senders = Executors.newFixedThreadPool(sessionCount);
        try {
            for (int i = 1; i <= sessionCount; i++) {
                Logger logger = LoggerFactory.getLogger(SMPPServiceManualClient.class.getName() + ".session-" + i);
                SMPPService service = new SMPPService(logger);
                String systemIdFromSmpp = service.bind(host, port, systemId, password, true, 10000);
                services.add(service);
                logger.info("Standalone session {}/{} bound as {}", i, sessionCount, systemIdFromSmpp);
            }

            List<Future<?>> sendTasks = new ArrayList<>();
            for (int i = 0; i < services.size(); i++) {
                final int sessionNumber = i + 1;
                final SMPPService service = services.get(i);
                sendTasks.add(senders.submit(() -> {
                    Logger logger = LoggerFactory.getLogger(
                            SMPPServiceManualClient.class.getName() + ".session-" + sessionNumber);
                    for (int messageNumber = 1; messageNumber <= messagesPerSession; messageNumber++) {
                        service.sendSubmitSM(sourceAddr, destAddr, true, content, dataCodingScheme);
                        logger.info("Session {}/{} submitted message {}/{}", sessionNumber,
                                sessionCount, messageNumber, messagesPerSession);
                        if (delayBetweenMessagesMs > 0 && messageNumber < messagesPerSession) {
                            Thread.sleep(delayBetweenMessagesMs);
                        }
                    }
                    logger.info("Session {}/{} keeping connection open for {} seconds to receive DLRs",
                            sessionNumber, sessionCount, waitSeconds);
                    Thread.sleep(waitSeconds * 1000L);
                    return null;
                }));
            }

            for (Future<?> sendTask : sendTasks) {
                sendTask.get();
            }
        } finally {
            senders.shutdownNow();
            for (SMPPService service : services) {
                service.unbind();
            }
            LoggerFactory.getLogger(SMPPServiceManualClient.class).info("All standalone sessions unbound");
        }
    }
}
