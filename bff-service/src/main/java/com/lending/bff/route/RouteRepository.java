package com.lending.bff.route;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Plain JDBC: three small tables, read as a whole and cached, so an ORM would add little. */
@Repository
public class RouteRepository {

    private final JdbcTemplate jdbc;

    public RouteRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, DownstreamService> services() {
        return jdbc.query("SELECT name, base_url, default_timeout_ms FROM downstream_services",
                        (rs, i) -> new DownstreamService(rs.getString(1), rs.getString(2), rs.getInt(3)))
                .stream().collect(Collectors.toMap(DownstreamService::name, Function.identity()));
    }

    /** Routes (all, or only enabled) with their enabled rules, in rule order. */
    public List<Route> routes(boolean enabledOnly) {
        Map<Long, List<RouteRule>> rulesByRoute = new LinkedHashMap<>();
        jdbc.query("SELECT route_id, rule_type, rule_order, params FROM route_rules WHERE enabled = TRUE "
                        + "ORDER BY route_id, rule_order",
                rs -> {
                    rulesByRoute.computeIfAbsent(rs.getLong(1), id -> new ArrayList<>())
                            .add(new RouteRule(rs.getString(2), rs.getInt(3), rs.getString(4)));
                });
        String sql = "SELECT id, http_method, public_path, service_name, downstream_method, downstream_path, "
                + "timeout_ms, enabled, description FROM api_routes"
                + (enabledOnly ? " WHERE enabled = TRUE" : "") + " ORDER BY id";
        return jdbc.query(sql, (rs, i) -> {
            long id = rs.getLong("id");
            Integer timeoutMs = rs.getObject("timeout_ms", Integer.class);
            return new Route(id, rs.getString("http_method"), rs.getString("public_path"),
                    rs.getString("service_name"), rs.getString("downstream_method"), rs.getString("downstream_path"),
                    timeoutMs, rs.getBoolean("enabled"), rs.getString("description"),
                    List.copyOf(rulesByRoute.getOrDefault(id, List.of())));
        });
    }

    @Transactional
    public long insert(Route route, Instant now) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement("INSERT INTO api_routes (http_method, public_path, service_name, "
                    + "downstream_method, downstream_path, timeout_ms, enabled, description, created_at, updated_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", new String[] {"id"});
            ps.setString(1, route.httpMethod());
            ps.setString(2, route.publicPath());
            ps.setString(3, route.serviceName());
            ps.setString(4, route.downstreamMethod());
            ps.setString(5, route.downstreamPath());
            ps.setObject(6, route.timeoutMs());
            ps.setBoolean(7, route.enabled());
            ps.setString(8, route.description());
            ps.setTimestamp(9, Timestamp.from(now));
            ps.setTimestamp(10, Timestamp.from(now));
            return ps;
        }, key);
        long id = key.getKey().longValue();
        for (RouteRule rule : route.rules()) {
            jdbc.update("INSERT INTO route_rules (route_id, rule_order, rule_type, params, enabled) "
                    + "VALUES (?, ?, ?, ?, TRUE)", id, rule.order(), rule.type(), rule.params());
        }
        return id;
    }

    public boolean setEnabled(long id, boolean enabled, Instant now) {
        return jdbc.update("UPDATE api_routes SET enabled = ?, updated_at = ? WHERE id = ?",
                enabled, Timestamp.from(now), id) == 1;
    }
}
