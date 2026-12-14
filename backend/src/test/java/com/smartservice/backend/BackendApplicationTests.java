package com.smartservice.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.test.context.support.WithMockUser;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BackendApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void contextLoads() {
	}

	@Test
	void generatedBasicCredentialsCannotAuthenticateApiRequests() throws Exception {
		mockMvc.perform(get("/api/users").with(httpBasic("user", "unusable")))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void reconciliationPreviewRequiresAuthentication() throws Exception {
		mockMvc.perform(get("/api/admin/recovery/events/complaints/1/preview"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	@WithMockUser(roles = "USER")
	void ordinaryUserCannotAccessReconciliationPreviewOrProposalApi() throws Exception {
		mockMvc.perform(get("/api/admin/recovery/events/complaints/1/preview"))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/admin/recovery/events/complaints/1/proposals")
				.contentType(org.springframework.http.MediaType.APPLICATION_JSON)
				.content("{\"previewFingerprint\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"reason\":\"review\",\"idempotencyKey\":\"123e4567-e89b-42d3-a456-426614174000\"}"))
				.andExpect(status().isForbidden());
	}

}
