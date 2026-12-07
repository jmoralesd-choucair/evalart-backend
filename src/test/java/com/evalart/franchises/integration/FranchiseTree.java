package com.evalart.franchises.integration;

import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.json.JsonMapper;

record FranchiseTree(WebTestClient client, String franchiseId, String branchId, String productId) {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    static FranchiseTree create(WebTestClient client, String suffix, int stock) {
        String franchise = post(client, "/api/v1/en/franchises", "{\"es_name\":\"Franquicia " + suffix + "\",\"en_name\":\"Franchise " + suffix + "\"}");
        String branchesUri = "/api/v1/en/franchises/" + franchise + "/branches";
        String branch = post(client, branchesUri, "{\"es_name\":\"Sucursal " + suffix + "\"}");
        String product = post(client, branchesUri + "/" + branch + "/products",
                "{\"es_name\":\"Producto " + suffix + "\",\"stock\":" + stock + "}");
        return new FranchiseTree(client, franchise, branch, product);
    }

    String franchiseUri() {
        return "/api/v1/en/franchises/" + franchiseId;
    }

    String branchUri() {
        return franchiseUri() + "/branches/" + branchId;
    }

    String productUri() {
        return branchUri() + "/products/" + productId;
    }

    private static String post(WebTestClient client, String uri, String body) {
        byte[] response = client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBody();
        return JSON.readTree(response).get("id").asText();
    }
}
