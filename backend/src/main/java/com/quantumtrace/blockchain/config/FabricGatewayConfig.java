package com.quantumtrace.blockchain.config;

import io.grpc.ChannelCredentials;
import io.grpc.Grpc;
import io.grpc.ManagedChannel;
import io.grpc.TlsChannelCredentials;
import org.hyperledger.fabric.client.Contract;
import org.hyperledger.fabric.client.Gateway;
import org.hyperledger.fabric.client.Hash;
import org.hyperledger.fabric.client.identity.Identities;
import org.hyperledger.fabric.client.identity.Identity;
import org.hyperledger.fabric.client.identity.Signer;
import org.hyperledger.fabric.client.identity.Signers;
import org.hyperledger.fabric.client.identity.X509Identity;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.InvalidKeyException;
import java.security.PrivateKey;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.concurrent.TimeUnit;

// Creates the Hyperledger Fabric Gateway connection only when quantumtrace.fabric.enabled=true.
@Configuration
@EnableConfigurationProperties(FabricProperties.class)
@ConditionalOnProperty(name = "quantumtrace.fabric.enabled", havingValue = "true")
public class FabricGatewayConfig {

    @Bean(destroyMethod = "shutdownNow")
    public ManagedChannel fabricGrpcChannel(FabricProperties props) throws IOException {
        ChannelCredentials credentials = TlsChannelCredentials.newBuilder()
                .trustManager(Path.of(props.getTlsCertPath()).toFile())
                .build();

        return Grpc.newChannelBuilder(props.getPeerEndpoint(), credentials)
                .overrideAuthority(props.getOverrideAuth())
                .build();
    }

    @Bean(destroyMethod = "close")
    public Gateway fabricGateway(ManagedChannel channel, FabricProperties props)
            throws IOException, CertificateException, InvalidKeyException {
        Identity identity = loadIdentity(props.getMspId(), Path.of(props.getCertPath()));
        Signer signer = loadSigner(Path.of(props.getKeyPath()));

        return Gateway.newInstance()
                .identity(identity)
                .signer(signer)
                .hash(Hash.SHA256)
                .connection(channel)
                .evaluateOptions(opt -> opt.withDeadlineAfter(props.getEvaluateTimeoutSeconds(), TimeUnit.SECONDS))
                .endorseOptions(opt -> opt.withDeadlineAfter(props.getEndorseTimeoutSeconds(), TimeUnit.SECONDS))
                .submitOptions(opt -> opt.withDeadlineAfter(props.getSubmitTimeoutSeconds(), TimeUnit.SECONDS))
                .commitStatusOptions(opt -> opt.withDeadlineAfter(props.getCommitStatusTimeoutSeconds(), TimeUnit.SECONDS))
                .connect();
    }

    @Bean
    public Contract quantumTraceContract(Gateway gateway, FabricProperties props) {
        return gateway.getNetwork(props.getChannelName()).getContract(props.getChaincodeName());
    }

    private Identity loadIdentity(String mspId, Path certPath) throws IOException, CertificateException {
        try (Reader reader = Files.newBufferedReader(certPath)) {
            X509Certificate certificate = Identities.readX509Certificate(reader);
            return new X509Identity(mspId, certificate);
        }
    }

    private Signer loadSigner(Path keyPath) throws IOException, InvalidKeyException {
        try (Reader reader = Files.newBufferedReader(keyPath)) {
            PrivateKey privateKey = Identities.readPrivateKey(reader);
            return Signers.newPrivateKeySigner(privateKey);
        }
    }
}

