package io.github.kenkanike.meteor.api.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.kenkanike.meteor.api.TestcontainersConfiguration;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "METEOR_PUBLIC_URL=https://meteor.example.app")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OAuthRedirectTest {

    @Autowired
    MockMvc mvc;

    @Test
    void sendsGitHubThePublicCallbackAddress() throws Exception {
        mvc.perform(get("/oauth2/authorization/github"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", Matchers.startsWith("https://github.com/login/oauth/authorize")))
                .andExpect(header().string("Location", Matchers.containsString(
                        "redirect_uri=https://meteor.example.app/login/oauth2/code/github")));
    }
}
