package no.fintlabs.slack;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

@Slf4j
public class SlackMessenger {

    @Value("${fint.kontroll.slack.api-url:https://slack.com/api/chat.postMessage}")
    private String slackApiUrl;

    @Value("${fint.kontroll.slack.bot-token:}")
    private String botToken;

    @Value("${fint.kontroll.slack.enabled:false}")
    private boolean slackEnabled;

    @Value("${fint.kontroll.authorization.authorized-org-id:}")
    private String authorizedOrgId;

    @Value("${fint.application-id:fint-kontroll-error-handling}")
    private String app;

    @Value("${fint.kontroll.slack.channel-id:}")
    private String errorChannelId;

    private final RestClient restClient;

    public SlackMessenger(RestClient restClient) {
        this.restClient = restClient;
    }

    @PostConstruct
    void validateChannelId() {
        if (errorChannelId == null || errorChannelId.isBlank()) {
            throw new IllegalStateException("fint.kontroll.slack.channel-id must be configured when Slack is enabled");
        }
        if (botToken == null || botToken.isBlank()) {
            throw new IllegalStateException("fint.kontroll.slack.bot-token must be configured when Slack is enabled");
        }
    }

    public boolean sendErrorMessage(String message) {
        String label = authorizedOrgId.isBlank() ? app : authorizedOrgId + " - " + app;
        String msg = "🔺 " + label + "🔺\n\n" + message;
        return sendMessage(new SlackMessage(errorChannelId, msg));
    }

    public boolean sendMessage(SlackMessage slackMessage) {
        log.debug("Sending Slack message; enabled={}", slackEnabled);

        if (slackEnabled) {
            if (botToken.isBlank()) {
                log.warn("Slack sending is enabled but no bot token is configured");
                return false;
            }

            try {
                SlackApiResponse responseBody = restClient.post()
                        .uri(slackApiUrl)
                        .headers(headers -> headers.setBearerAuth(botToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(slackMessage)
                        .exchange((_, response) -> {
                            if (response.getStatusCode().isError()) {
                                throw response.createException();
                            }
                            return response.bodyTo(SlackApiResponse.class);
                        });
                if (responseBody != null && responseBody.ok()) {
                    return true;
                }

                log.warn("Slack rejected the error notification: {}",
                        responseBody == null ? "empty response" : responseBody.error());
            } catch (Exception e) {
                log.warn("Unable to send Slack error notification", e);
            }
        }
        return false;
    }
}
