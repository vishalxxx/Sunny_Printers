package repository;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import model.JobCard;
import model.JobCardSummary;
import utils.DBConnection;

/**
 * CRUD operations for the job_cards table.
 * Schema migration (CREATE TABLE IF NOT EXISTS) is applied on first use
 * via {@link #ensureSchema(Connection)}, so no separate migration file is needed.
 */
public class JobCardRepository {

    // ── Schema ────────────────────────────────────────────────────────────────

    private static final String CREATE_TABLE = """
            CREATE TABLE IF NOT EXISTS job_cards (
                uuid                   TEXT PRIMARY KEY,
                job_card_number        TEXT NOT NULL,
                job_uuid               TEXT NOT NULL REFERENCES jobs(uuid),
                card_date              TEXT,
                printing_type          TEXT,
                printing_set           TEXT,
                set_colour             TEXT,
                ps_plate               TEXT,
                ctp_plates             TEXT,
                v_pon                  TEXT,
                printing_instructions  TEXT,
                paper_specifications   TEXT,
                paper_instructions     TEXT,
                machine_name           TEXT,
                machine_size           TEXT,
                machine_instructions   TEXT,
                cutting_instructions   TEXT,
                other_instructions     TEXT,
                binding_status         TEXT NOT NULL DEFAULT 'PENDING',
                folding_status         TEXT NOT NULL DEFAULT 'PENDING',
                perfect_binding_status TEXT NOT NULL DEFAULT 'PENDING',
                pin_stitching_status   TEXT NOT NULL DEFAULT 'PENDING',
                complete_book_status   TEXT NOT NULL DEFAULT 'PENDING',
                final_counter          INTEGER,
                actual_printed_qty     INTEGER,
                wastage_qty            INTEGER,
                production_remarks     TEXT,
                operator_name          TEXT,
                operator_signature     TEXT,
                prepared_by            TEXT,
                checked_by             TEXT,
                authorized_by          TEXT,
                sync_status            TEXT NOT NULL DEFAULT 'PENDING',
                sync_version           INTEGER NOT NULL DEFAULT 1,
                is_deleted             INTEGER NOT NULL DEFAULT 0,
                is_active              INTEGER NOT NULL DEFAULT 1,
                created_at             TEXT DEFAULT CURRENT_TIMESTAMP,
                updated_at             TEXT DEFAULT CURRENT_TIMESTAMP
            )
            """;

    /** Idempotent – call before every public method so production DB auto-migrates. */
    public static void ensureSchema(Connection con) throws SQLException {
        try (Statement st = con.createStatement()) {
            st.execute(CREATE_TABLE);
            // Add unique index on job_uuid so only one active card per job
            st.execute("""
                    CREATE UNIQUE INDEX IF NOT EXISTS uq_job_cards_job_uuid
                    ON job_cards(job_uuid)
                    WHERE is_deleted = 0
                    """);
        }
    }

    // ── Auto-number ───────────────────────────────────────────────────────────

    /**
     * Generates the next job card number, e.g. JC-2024-0001.
     * Thread-safe; runs inside a transaction in the caller.
     */
    private String nextCardNumber(Connection con) throws SQLException {
        String year = String.valueOf(LocalDate.now().getYear());
        String sql = """
                SELECT COUNT(*) FROM job_cards
                WHERE job_card_number LIKE ?
                """;
        int count = 0;
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, "JC-" + year + "-%");
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) count = rs.getInt(1);
            }
        }
        return String.format("JC-%s-%04d", year, count + 1);
    }

    // ── Fetch ─────────────────────────────────────────────────────────────────

    /** Returns the active job card for the given job, or {@code null} if none. */
    public JobCard findByJobUuid(String jobUuid) {
        try (Connection con = DBConnection.getConnection()) {
            ensureSchema(con);
            return findByJobUuid(con, jobUuid);
        } catch (Exception e) {
            service.LoggerService.error("JobCardRepository.findByJobUuid failed: " + e.getMessage(), getClass(), e);
            return null;
        }
    }

    public JobCard findByJobUuid(Connection con, String jobUuid) throws SQLException {
        ensureSchema(con);
        String sql = """
                SELECT * FROM job_cards
                WHERE job_uuid = ? AND is_deleted = 0
                LIMIT 1
                """;
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, jobUuid);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return map(rs);
            }
        }
        return null;
    }

    /** Returns all active job cards joined with their parent Job and Client details. */
    public List<JobCardSummary> findAllWithJobDetails() {
        List<JobCardSummary> list = new ArrayList<>();
        String sql = """
                SELECT jc.uuid, jc.job_card_number, jc.card_date,
                       jc.binding_status, jc.folding_status, jc.perfect_binding_status,
                       jc.pin_stitching_status, jc.complete_book_status,
                       j.uuid AS job_uuid, j.job_code, j.job_title, j.job_date, j.delivery_date, j.status AS job_status,
                       j.client_uuid, c.business_name AS client_business_name
                FROM job_cards jc
                INNER JOIN jobs j ON j.uuid = jc.job_uuid
                LEFT JOIN clients c ON c.uuid = j.client_uuid
                WHERE COALESCE(jc.is_deleted, 0) = 0
                  AND COALESCE(j.is_deleted, 0) = 0
                ORDER BY jc.created_at DESC, jc.job_card_number DESC
                """;
        try (Connection con = DBConnection.getConnection()) {
            ensureSchema(con);
            try (PreparedStatement ps = con.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    JobCardSummary s = new JobCardSummary();
                    s.setUuid(rs.getString("uuid"));
                    String jobCode = rs.getString("job_code");
                    s.setJobCardNumber((jobCode != null && !jobCode.isBlank()) ? jobCode : rs.getString("job_card_number"));
                    s.setCardDate(parseLocalDate(rs.getString("card_date")));
                    s.setJobUuid(rs.getString("job_uuid"));
                    s.setJobCode(rs.getString("job_code"));
                    s.setJobTitle(rs.getString("job_title"));
                    s.setJobDate(parseLocalDate(rs.getString("job_date")));
                    s.setDeliveryDate(parseLocalDate(rs.getString("delivery_date")));
                    s.setJobStatus(rs.getString("job_status"));
                    s.setClientUuid(rs.getString("client_uuid"));
                    s.setClientBusinessName(rs.getString("client_business_name"));
                    s.setBindingStatus(nvl(rs.getString("binding_status"), "PENDING"));
                    s.setFoldingStatus(nvl(rs.getString("folding_status"), "PENDING"));
                    s.setPerfectBindingStatus(nvl(rs.getString("perfect_binding_status"), "PENDING"));
                    s.setPinStitchingStatus(nvl(rs.getString("pin_stitching_status"), "PENDING"));
                    s.setCompleteBookStatus(nvl(rs.getString("complete_book_status"), "PENDING"));
                    list.add(s);
                }
            }
        } catch (Exception e) {
            service.LoggerService.error("JobCardRepository.findAllWithJobDetails failed: " + e.getMessage(), getClass(), e);
        }
        return list;
    }

    private static LocalDate parseLocalDate(String val) {
        if (val == null || val.isBlank()) return null;
        try {
            return LocalDate.parse(val.trim().length() > 10 ? val.trim().substring(0, 10) : val.trim());
        } catch (Exception ignored) {
            return null;
        }
    }

    // ── Insert ────────────────────────────────────────────────────────────────

    public JobCard insert(JobCard card) {
        try (Connection con = DBConnection.getConnection()) {
            ensureSchema(con);
            con.setAutoCommit(false);
            try {
                String uuid   = UUID.randomUUID().toString();
                String number = (card.getJobCardNumber() != null && !card.getJobCardNumber().isBlank())
                        ? card.getJobCardNumber().trim()
                        : nextCardNumber(con);
                card.setUuid(uuid);
                card.setJobCardNumber(number);
                if (card.getCardDate() == null) card.setCardDate(LocalDate.now());

                String sql = """
                        INSERT INTO job_cards (
                            uuid, job_card_number, job_uuid, card_date,
                            printing_type, printing_set, set_colour, ps_plate, ctp_plates, v_pon, printing_instructions,
                            paper_specifications, paper_instructions,
                            machine_name, machine_size, machine_instructions, cutting_instructions, other_instructions,
                            binding_status, folding_status, perfect_binding_status, pin_stitching_status, complete_book_status,
                            final_counter, actual_printed_qty, wastage_qty, production_remarks, operator_name, operator_signature,
                            prepared_by, checked_by, authorized_by,
                            sync_status, sync_version, is_deleted, is_active
                        ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                        """;
                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    bind(ps, card);
                    ps.executeUpdate();
                }
                con.commit();
                return card;
            } catch (Exception e) {
                con.rollback();
                throw e;
            }
        } catch (Exception e) {
            service.LoggerService.error("JobCardRepository.insert failed: " + e.getMessage(), getClass(), e);
            return null;
        }
    }

    // ── Update ────────────────────────────────────────────────────────────────

    public boolean update(JobCard card) {
        try (Connection con = DBConnection.getConnection()) {
            ensureSchema(con);
            con.setAutoCommit(false);
            try {
                String sql = """
                        UPDATE job_cards SET
                            card_date = ?, printing_type = ?, printing_set = ?, set_colour = ?,
                            ps_plate = ?, ctp_plates = ?, v_pon = ?, printing_instructions = ?,
                            paper_specifications = ?, paper_instructions = ?,
                            machine_name = ?, machine_size = ?, machine_instructions = ?,
                            cutting_instructions = ?, other_instructions = ?,
                            binding_status = ?, folding_status = ?, perfect_binding_status = ?,
                            pin_stitching_status = ?, complete_book_status = ?,
                            final_counter = ?, actual_printed_qty = ?, wastage_qty = ?,
                            production_remarks = ?, operator_name = ?, operator_signature = ?,
                            prepared_by = ?, checked_by = ?, authorized_by = ?,
                            sync_status = 'PENDING', sync_version = sync_version + 1,
                            updated_at = CURRENT_TIMESTAMP
                        WHERE uuid = ? AND is_deleted = 0
                        """;
                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    int i = 1;
                    ps.setString(i++, card.getCardDate() != null ? card.getCardDate().toString() : null);
                    ps.setString(i++, card.getPrintingType());
                    ps.setString(i++, card.getPrintingSet());
                    ps.setString(i++, card.getSetColour());
                    ps.setString(i++, card.getPsPlate());
                    ps.setString(i++, card.getCtpPlates());
                    ps.setString(i++, card.getVPon());
                    ps.setString(i++, card.getPrintingInstructions());
                    ps.setString(i++, card.getPaperSpecifications());
                    ps.setString(i++, card.getPaperInstructions());
                    ps.setString(i++, card.getMachineName());
                    ps.setString(i++, card.getMachineSize());
                    ps.setString(i++, card.getMachineInstructions());
                    ps.setString(i++, card.getCuttingInstructions());
                    ps.setString(i++, card.getOtherInstructions());
                    ps.setString(i++, card.getBindingStatus());
                    ps.setString(i++, card.getFoldingStatus());
                    ps.setString(i++, card.getPerfectBindingStatus());
                    ps.setString(i++, card.getPinStitchingStatus());
                    ps.setString(i++, card.getCompleteBookStatus());
                    setNullableInt(ps, i++, card.getFinalCounter());
                    setNullableInt(ps, i++, card.getActualPrintedQty());
                    setNullableInt(ps, i++, card.getWastageQty());
                    ps.setString(i++, card.getProductionRemarks());
                    ps.setString(i++, card.getOperatorName());
                    ps.setString(i++, card.getOperatorSignature());
                    ps.setString(i++, card.getPreparedBy());
                    ps.setString(i++, card.getCheckedBy());
                    ps.setString(i,   card.getAuthorizedBy());
                    // WHERE clause placeholder (after the last SET column)
                    ps.setString(30, card.getUuid());
                    ps.executeUpdate();
                }
                con.commit();
                return true;
            } catch (Exception e) {
                con.rollback();
                throw e;
            }
        } catch (Exception e) {
            service.LoggerService.error("JobCardRepository.update failed: " + e.getMessage(), getClass(), e);
            return false;
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void bind(PreparedStatement ps, JobCard card) throws SQLException {
        int i = 1;
        ps.setString(i++, card.getUuid());
        ps.setString(i++, card.getJobCardNumber());
        ps.setString(i++, card.getJobUuid());
        ps.setString(i++, card.getCardDate() != null ? card.getCardDate().toString() : null);
        ps.setString(i++, card.getPrintingType());
        ps.setString(i++, card.getPrintingSet());
        ps.setString(i++, card.getSetColour());
        ps.setString(i++, card.getPsPlate());
        ps.setString(i++, card.getCtpPlates());
        ps.setString(i++, card.getVPon());
        ps.setString(i++, card.getPrintingInstructions());
        ps.setString(i++, card.getPaperSpecifications());
        ps.setString(i++, card.getPaperInstructions());
        ps.setString(i++, card.getMachineName());
        ps.setString(i++, card.getMachineSize());
        ps.setString(i++, card.getMachineInstructions());
        ps.setString(i++, card.getCuttingInstructions());
        ps.setString(i++, card.getOtherInstructions());
        ps.setString(i++, card.getBindingStatus());
        ps.setString(i++, card.getFoldingStatus());
        ps.setString(i++, card.getPerfectBindingStatus());
        ps.setString(i++, card.getPinStitchingStatus());
        ps.setString(i++, card.getCompleteBookStatus());
        setNullableInt(ps, i++, card.getFinalCounter());
        setNullableInt(ps, i++, card.getActualPrintedQty());
        setNullableInt(ps, i++, card.getWastageQty());
        ps.setString(i++, card.getProductionRemarks());
        ps.setString(i++, card.getOperatorName());
        ps.setString(i++, card.getOperatorSignature());
        ps.setString(i++, card.getPreparedBy());
        ps.setString(i++, card.getCheckedBy());
        ps.setString(i++, card.getAuthorizedBy());
        ps.setString(i++, card.getSyncStatus());
        ps.setInt(i++, card.getSyncVersion());
        ps.setInt(i++, card.getIsDeleted());
        ps.setInt(i, card.getIsActive());
    }

    private JobCard map(ResultSet rs) throws SQLException {
        JobCard c = new JobCard();
        c.setUuid(rs.getString("uuid"));
        c.setJobCardNumber(rs.getString("job_card_number"));
        c.setJobUuid(rs.getString("job_uuid"));

        String d = rs.getString("card_date");
        if (d != null && !d.isBlank()) {
            try { c.setCardDate(LocalDate.parse(d)); } catch (Exception ignored) {}
        }

        c.setPrintingType(rs.getString("printing_type"));
        c.setPrintingSet(rs.getString("printing_set"));
        c.setSetColour(rs.getString("set_colour"));
        c.setPsPlate(rs.getString("ps_plate"));
        c.setCtpPlates(rs.getString("ctp_plates"));
        c.setVPon(rs.getString("v_pon"));
        c.setPrintingInstructions(rs.getString("printing_instructions"));
        c.setPaperSpecifications(rs.getString("paper_specifications"));
        c.setPaperInstructions(rs.getString("paper_instructions"));
        c.setMachineName(rs.getString("machine_name"));
        c.setMachineSize(rs.getString("machine_size"));
        c.setMachineInstructions(rs.getString("machine_instructions"));
        c.setCuttingInstructions(rs.getString("cutting_instructions"));
        c.setOtherInstructions(rs.getString("other_instructions"));
        c.setBindingStatus(nvl(rs.getString("binding_status"), "PENDING"));
        c.setFoldingStatus(nvl(rs.getString("folding_status"), "PENDING"));
        c.setPerfectBindingStatus(nvl(rs.getString("perfect_binding_status"), "PENDING"));
        c.setPinStitchingStatus(nvl(rs.getString("pin_stitching_status"), "PENDING"));
        c.setCompleteBookStatus(nvl(rs.getString("complete_book_status"), "PENDING"));

        int fc = rs.getInt("final_counter");
        if (!rs.wasNull()) c.setFinalCounter(fc);
        int ap = rs.getInt("actual_printed_qty");
        if (!rs.wasNull()) c.setActualPrintedQty(ap);
        int wq = rs.getInt("wastage_qty");
        if (!rs.wasNull()) c.setWastageQty(wq);

        c.setProductionRemarks(rs.getString("production_remarks"));
        c.setOperatorName(rs.getString("operator_name"));
        c.setOperatorSignature(rs.getString("operator_signature"));
        c.setPreparedBy(rs.getString("prepared_by"));
        c.setCheckedBy(rs.getString("checked_by"));
        c.setAuthorizedBy(rs.getString("authorized_by"));
        c.setSyncStatus(rs.getString("sync_status"));
        c.setSyncVersion(rs.getInt("sync_version"));
        c.setIsDeleted(rs.getInt("is_deleted"));
        c.setIsActive(rs.getInt("is_active"));
        c.setCreatedAt(rs.getString("created_at"));
        c.setUpdatedAt(rs.getString("updated_at"));
        return c;
    }

    private static void setNullableInt(PreparedStatement ps, int idx, Integer val) throws SQLException {
        if (val == null) ps.setNull(idx, Types.INTEGER);
        else ps.setInt(idx, val);
    }

    private static String nvl(String v, String def) {
        return (v == null || v.isBlank()) ? def : v;
    }
}
