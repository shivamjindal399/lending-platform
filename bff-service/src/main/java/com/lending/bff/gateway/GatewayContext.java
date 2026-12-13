package com.lending.bff.gateway;

import com.lending.bff.route.Route;
import java.util.HashMap;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Everything known about one public request while it moves through the rules and the proxy.
 * Rules fill in the trusted identity (userId, customerId...). Nothing here comes from
 * client-supplied X-User-* headers: those are never read.
 */
public class GatewayContext {

    private final Route route;
    private final Map<String, String> pathVariables;
    private final String clientIp;
    private final String accessToken;
    private final byte[] body;
    private final JsonMapper jsonMapper;
    private JsonNode bodyJson;

    private String userId;
    private String sessionId;
    private String mobile;
    private String customerId;
    private String customerStatus;

    public GatewayContext(Route route, Map<String, String> pathVariables, String clientIp, String accessToken,
                          byte[] body, JsonMapper jsonMapper) {
        this.route = route;
        this.pathVariables = pathVariables;
        this.clientIp = clientIp;
        this.accessToken = accessToken;
        this.body = body;
        this.jsonMapper = jsonMapper;
    }

    /** Request body as JSON (parsed once, on first use). Missing or invalid body = empty object. */
    public JsonNode bodyJson() {
        if (bodyJson == null) {
            try {
                bodyJson = body.length == 0 ? jsonMapper.createObjectNode() : jsonMapper.readTree(body);
            } catch (RuntimeException e) {
                bodyJson = jsonMapper.createObjectNode();
            }
        }
        return bodyJson;
    }

    public void authenticated(String userId, String sessionId, String mobile) {
        this.userId = userId;
        this.sessionId = sessionId;
        this.mobile = mobile;
    }

    public void customer(String customerId, String status) {
        this.customerId = customerId;
        this.customerStatus = status;
    }

    /** Values usable in downstream path templates: path variables + resolved identity. */
    public Map<String, String> templateValues() {
        Map<String, String> values = new HashMap<>(pathVariables);
        if (userId != null) values.put("userId", userId);
        if (sessionId != null) values.put("sessionId", sessionId);
        if (customerId != null) values.put("customerId", customerId);
        return values;
    }

    public Route route() { return route; }
    public String clientIp() { return clientIp; }
    public String accessToken() { return accessToken; }
    public byte[] body() { return body; }
    public String userId() { return userId; }
    public String sessionId() { return sessionId; }
    public String mobile() { return mobile; }
    public String customerId() { return customerId; }
    public String customerStatus() { return customerStatus; }
}
