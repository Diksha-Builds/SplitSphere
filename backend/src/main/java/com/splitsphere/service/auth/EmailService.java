package com.splitsphere.service.auth;

import com.splitsphere.config.AppConfig;
import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Sends transactional email verification OTP messages via SMTP using externalized
 * settings from splitsphere.properties (never hardcoded credentials).
 */
public class EmailService {

    public void sendVerificationOtp(String recipientEmail, String recipientName, String otp, int expiryMinutes) {
        if (!AppConfig.isSmtpConfigured()) {
            throw new IllegalStateException("SMTP is not configured on this server.");
        }

        String host = AppConfig.getSmtpHost();
        int port = AppConfig.getSmtpPort();
        String username = AppConfig.getSmtpUsername();
        String password = AppConfig.getSmtpPassword();
        String from = AppConfig.getSmtpFrom();
        boolean auth = AppConfig.isSmtpAuthEnabled();
        boolean startTls = AppConfig.isSmtpStartTlsEnabled();
        boolean ssl = AppConfig.isSmtpSslEnabled();

        Properties props = new Properties();
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", String.valueOf(port));
        props.put("mail.smtp.auth", String.valueOf(auth));
        props.put("mail.smtp.starttls.enable", String.valueOf(startTls));
        props.put("mail.smtp.ssl.enable", String.valueOf(ssl));
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.writetimeout", "10000");

        Session session = auth
                ? Session.getInstance(props, new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(username, password);
                    }
                })
                : Session.getInstance(props);

        try {
            MimeMessage message = new MimeMessage(session);
            message.setFrom(new InternetAddress(from));
            message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(recipientEmail, false));
            message.setSubject("SplitSphere email verification code", StandardCharsets.UTF_8.name());

            String safeName = (recipientName == null || recipientName.isBlank()) ? "there" : recipientName.trim();
            String body = "Hi " + safeName + ",\n\n"
                    + "Your SplitSphere verification code is: " + otp + "\n\n"
                    + "This code is valid for " + expiryMinutes + " minutes.\n"
                    + "If you did not create a SplitSphere account, you can safely ignore this email.\n\n"
                    + "— SplitSphere";
            message.setText(body, StandardCharsets.UTF_8.name());
            Transport.send(message);
        } catch (MessagingException e) {
            throw new IllegalStateException("Could not send verification email via SMTP.", e);
        }
    }
}
