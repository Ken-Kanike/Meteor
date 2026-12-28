package io.github.kenkanike.meteor.api.target;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import io.github.kenkanike.meteor.api.user.UserService;
import io.github.kenkanike.meteor.api.web.NotFoundException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class TargetVerificationTest {

    static final Map<String, List<String>> PUBLISHED = new ConcurrentHashMap<>();

    @MockitoBean
    DnsChallengeSource dns;

    @MockitoBean
    FileChallengeSource file;

    @BeforeEach
    void publishFromTheMap() {
        when(dns.method()).thenReturn(VerificationMethod.DNS);
        when(file.method()).thenReturn(VerificationMethod.FILE);
        when(dns.read(anyString())).thenAnswer(call -> PUBLISHED.getOrDefault("dns:" + call.getArgument(0), List.of()));
        when(file.read(anyString())).thenAnswer(call -> PUBLISHED.getOrDefault("file:" + call.getArgument(0), List.of()));
    }

    @Autowired
    TargetService targets;

    @Autowired
    UserService users;

    private UUID newUser(long githubId) {
        return users.signIn(githubId, "u" + githubId, null).getId();
    }

    @Test
    void hostPassesWhenItPublishesItsChallengeByDns() {
        UUID user = newUser(4001);
        TargetService.NewChallenge started = targets.start(user, "API.example.com", VerificationMethod.DNS);
        PUBLISHED.put("dns:api.example.com", List.of("unrelated", started.challenge()));

        Target verified = targets.verify(user, started.target().getId());

        assertThat(started.challenge()).startsWith(TargetService.CHALLENGE_PREFIX);
        assertThat(verified.getStatus()).isEqualTo(TargetStatus.VERIFIED);
        assertThat(verified.getExpiresAt()).isAfter(verified.getVerifiedAt());
        assertThat(targets.verifiedHosts(user)).containsExactly("api.example.com");
    }

    @Test
    void hostFailsWithAWrongOrOldChallenge() {
        UUID user = newUser(4002);
        TargetService.NewChallenge first = targets.start(user, "shop.example.com", VerificationMethod.FILE);
        TargetService.NewChallenge second = targets.start(user, "shop.example.com", VerificationMethod.FILE);
        PUBLISHED.put("file:shop.example.com", List.of(first.challenge()));

        Target checked = targets.verify(user, second.target().getId());

        assertThat(second.target().getId()).isEqualTo(first.target().getId());
        assertThat(checked.getStatus()).isEqualTo(TargetStatus.FAILED);
        assertThat(targets.verifiedHosts(user)).isEmpty();
    }

    @Test
    void verificationIsPerUser() {
        UUID owner = newUser(4003);
        UUID other = newUser(4004);
        TargetService.NewChallenge started = targets.start(owner, "owned.example.com", VerificationMethod.DNS);
        PUBLISHED.put("dns:owned.example.com", List.of(started.challenge()));
        targets.verify(owner, started.target().getId());

        assertThat(targets.verifiedHosts(other)).isEmpty();
        assertThatThrownBy(() -> targets.verify(other, started.target().getId()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void storesOnlyTheChallengeHash() {
        UUID user = newUser(4005);
        TargetService.NewChallenge started = targets.start(user, "hash.example.com", VerificationMethod.DNS);

        assertThat(started.target().getChallengeHash()).hasSize(64).doesNotContain(started.challenge());
    }
}
