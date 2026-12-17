package com.claimpilot.coverage;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Repository
public class ClauseRepository {
    public record Clause(long id, String incidentType, boolean covered, double maxAmount, double deductible, String text) {}

    private static final String COLS = "id, incident_type, covered, max_amount, deductible, clause_text";
    private static final RowMapper<Clause> MAPPER = (rs, i) -> new Clause(
            rs.getLong("id"), rs.getString("incident_type"), rs.getBoolean("covered"),
            rs.getDouble("max_amount"), rs.getDouble("deductible"), rs.getString("clause_text"));

    private final JdbcTemplate jdbc;

    public ClauseRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public int embeddedCount() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM policy_clause WHERE embedding IS NOT NULL", Integer.class);
        return n == null ? 0 : n;
    }

    public List<Clause> searchByVector(List<Double> embedding, int limit) {
        return jdbc.query("SELECT " + COLS + " FROM policy_clause WHERE embedding IS NOT NULL ORDER BY embedding <=> ?::vector LIMIT ?",
                MAPPER, literal(embedding), limit);
    }

    public List<Clause> searchByText(String query, int limit) {
        return jdbc.query("SELECT " + COLS + " FROM policy_clause "
                        + "ORDER BY ts_rank(to_tsvector('english', clause_text), plainto_tsquery('english', ?)) DESC, id LIMIT ?",
                MAPPER, query, limit);
    }

    public Optional<Clause> findByIncidentType(String type) {
        return jdbc.query("SELECT " + COLS + " FROM policy_clause WHERE incident_type = ?", MAPPER, type).stream().findFirst();
    }

    public List<Clause> missingEmbeddings() {
        return jdbc.query("SELECT " + COLS + " FROM policy_clause WHERE embedding IS NULL", MAPPER);
    }

    public void saveEmbedding(long id, List<Double> embedding) {
        jdbc.update("UPDATE policy_clause SET embedding = ?::vector WHERE id = ?", literal(embedding), id);
    }

    private static String literal(List<Double> v) {
        return v.stream().map(String::valueOf).collect(Collectors.joining(",", "[", "]"));
    }
}
