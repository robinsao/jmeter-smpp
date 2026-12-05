package kh.com.mycompany;

import org.apache.jmeter.config.Arguments;
import org.apache.jmeter.protocol.java.sampler.AbstractJavaSamplerClient;
import org.apache.jmeter.protocol.java.sampler.JavaSamplerContext;
import org.apache.jmeter.samplers.SampleResult;
import org.jsmpp.InvalidResponseException;
import org.jsmpp.PDUException;
import org.jsmpp.extra.NegativeResponseException;
import org.jsmpp.extra.ResponseTimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Serializable;

public class MySMPPSampler extends AbstractJavaSamplerClient implements Serializable {

    private static final String PARAM_SMPP_HOST = "smppHost";
    private static final String PARAM_SMPP_PORT = "smppPort";
    private static final String PARAM_SMPP_SYSTEM_ID = "smppBindSystemId";
    private static final String PARAM_SMPP_PASSWORD = "smppBindPassword";
    private static final String PARAM_SMPP_REQ_DLR = "smppReqDLR";
    private static final String PARAM_SMPP_LOG_RECEIVED_DLR = "smppLogReceivedDLR";
    private static final String PARAM_SMPP_MESSAGE_CONTENT = "smppMessageContent";
    private static final String PARAM_SMPP_DATA_CODING_SCHEME = "smppDataCodingScheme";
    private static final String PARAM_SMPP_SRC_ADDR = "smppSourceAddr";
    private static final String PARAM_SMPP_DEST_ADDR = "smppDestAddr";
    private static final String PARAM_SMPP_CMD_TIMEOUT_MILLISECONDS = "cmdTimeoutMS";

    private Logger logger;
    private SMPPService smppService;

    @Override
    public void setupTest(JavaSamplerContext context) {
        this.logger = LoggerFactory.getLogger("MyLogger");
        this.smppService = new SMPPService(this.logger);

        try {
            this.smppService.bind(context.getParameter(PARAM_SMPP_HOST),
                    context.getIntParameter(PARAM_SMPP_PORT),
                    context.getParameter(PARAM_SMPP_SYSTEM_ID),
                    context.getParameter(PARAM_SMPP_PASSWORD),
                    Boolean.parseBoolean(context.getParameter(PARAM_SMPP_LOG_RECEIVED_DLR, "true")),
                    context.getIntParameter(PARAM_SMPP_CMD_TIMEOUT_MILLISECONDS));
        } catch (IOException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
        }
    }

    @Override
    public void teardownTest(JavaSamplerContext context) {
        logger.info("Unbinding SMPP");
        smppService.unbind();
    }

    @Override
    public Arguments getDefaultParameters() {

        Arguments defaultParameters = new Arguments();
        defaultParameters.addArgument(PARAM_SMPP_HOST, "127.0.0.1");
        defaultParameters.addArgument(PARAM_SMPP_PORT, "2775");
        defaultParameters.addArgument(PARAM_SMPP_SYSTEM_ID, "test");
        defaultParameters.addArgument(PARAM_SMPP_PASSWORD, "test");
        defaultParameters.addArgument(PARAM_SMPP_REQ_DLR, "true");
        defaultParameters.addArgument(PARAM_SMPP_LOG_RECEIVED_DLR, "true");
        defaultParameters.addArgument(PARAM_SMPP_MESSAGE_CONTENT, "jSMPP simplify SMPP on Java platform");
        defaultParameters.addArgument(PARAM_SMPP_DATA_CODING_SCHEME, "0");
        defaultParameters.addArgument(PARAM_SMPP_SRC_ADDR, "cellcard");
        defaultParameters.addArgument(PARAM_SMPP_DEST_ADDR, "85585663377");
        defaultParameters.addArgument(PARAM_SMPP_CMD_TIMEOUT_MILLISECONDS, "10000");

        return defaultParameters;
    }

    @Override
    public SampleResult runTest(JavaSamplerContext ctxt) {
        logger.info(
                "Hello from " + ctxt.getJMeterVariables().getThreadName() + "--"
                        + ctxt.getJMeterVariables().getIteration());

        SampleResult sampleResult = new SampleResult();
        sampleResult.sampleStart();
        boolean enableDlr = Boolean.parseBoolean(ctxt.getParameter(PARAM_SMPP_REQ_DLR, "true"));

        boolean success = false;
        try {
            String srcAddr = ctxt.getParameter(PARAM_SMPP_SRC_ADDR);
            String destAddr = ctxt.getParameter(PARAM_SMPP_DEST_ADDR);
            String content = ctxt.getParameter(PARAM_SMPP_MESSAGE_CONTENT);
            int dataCodingScheme = ctxt.getIntParameter(PARAM_SMPP_DATA_CODING_SCHEME, 0);
            this.smppService.sendSubmitSM(srcAddr, destAddr, enableDlr, content, dataCodingScheme);
            success = true;
        } catch (PDUException e) {
            // Invalid PDU parameter
            logger.error("Invalid PDU parameter", e);
        } catch (ResponseTimeoutException e) {
            // Response timeout
            logger.error("Response timeout", e);
        } catch (InvalidResponseException e) {
            // Invalid response
            logger.error("Receive invalid response", e);
        } catch (NegativeResponseException e) {
            // Receiving negative response (non-zero command_status)
            logger.error("Receive negative response", e);
        } catch (IOException e) {
            logger.error("IO error occurred", e);
        } finally {
            sampleResult.sampleEnd();
            sampleResult.setSuccessful(success);
        }

        // sampleResult.setResponseMessage(e.getMessage());

        return sampleResult;
    }

}
