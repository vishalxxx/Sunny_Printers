package service;

import model.CtpPlate;
import model.Job;
import model.JobCard;
import model.JobCardSummary;
import model.Printing;
import model.Paper;
import model.JobItem;
import repository.CtpItemRepository;
import repository.JobCardRepository;
import repository.PrintingItemRepository;
import repository.PaperItemRepository;

import java.util.List;

/**
 * Business-layer facade for Job Card operations.
 */
public class JobCardService {

    private final JobCardRepository repo = new JobCardRepository();

    /** Returns all active job cards with linked job and client details. */
    public List<JobCardSummary> getAllJobCards() {
        return repo.findAllWithJobDetails();
    }

    /** Returns the existing job card for a job, or {@code null} if not yet generated. */
    public JobCard getCardForJob(String jobUuid) {
        return repo.findByJobUuid(jobUuid);
    }

    /**
     * Generates a new Job Card pre-populated from the given job and its items,
     * persists it, and returns it.  If a card already exists, returns the existing one.
     */
    public JobCard generateOrGet(Job job, List<JobItem> items) {
        if (job == null) return null;

        // Return existing card if already generated (keep Job Card Number synced with Job Number)
        JobCard existing = repo.findByJobUuid(job.getUuid());
        if (existing != null) {
            if (job.getJobNo() != null && !job.getJobNo().isBlank()) {
                existing.setJobCardNumber(job.getJobNo());
            }
            if ((existing.getCtpPlates() == null || existing.getCtpPlates().isBlank()) && items != null) {
                CtpItemRepository ctpRepo = new CtpItemRepository();
                for (JobItem ji : items) {
                    if ("CTP".equalsIgnoreCase(ji.getType())) {
                        CtpPlate ctp = ctpRepo.findByJobItemUuid(ji.getUuid());
                        String ctpVal = formatCtpValue(ctp);
                        if (!ctpVal.isEmpty()) {
                            existing.setCtpPlates(ctpVal);
                            break;
                        }
                    }
                }
            }
            return existing;
        }

        JobCard card = new JobCard();
        card.setJobUuid(job.getUuid());
        if (job.getJobNo() != null && !job.getJobNo().isBlank()) {
            card.setJobCardNumber(job.getJobNo());
        }

        // Pre-fill from first printing item
        PrintingItemRepository pir = new PrintingItemRepository();
        if (items != null) {
            for (JobItem ji : items) {
                if ("Printing".equalsIgnoreCase(ji.getType())) {
                    Printing p = pir.findByJobItemUuid(ji.getUuid());
                    if (p != null) {
                        card.setPrintingSet(p.getSets());
                        card.setSetColour(p.getColor());
                        card.setPrintingType(p.getSide());
                        break;
                    }
                }
            }

            // Pre-fill CTP Quantity + Backing from first CTP item
            CtpItemRepository ctpRepo = new CtpItemRepository();
            for (JobItem ji : items) {
                if ("CTP".equalsIgnoreCase(ji.getType())) {
                    CtpPlate ctp = ctpRepo.findByJobItemUuid(ji.getUuid());
                    String ctpVal = formatCtpValue(ctp);
                    if (!ctpVal.isEmpty()) {
                        card.setCtpPlates(ctpVal);
                        break;
                    }
                }
            }

            // Pre-fill from first paper item
            PaperItemRepository paperRepo = new PaperItemRepository();
            for (JobItem ji : items) {
                if ("Paper".equalsIgnoreCase(ji.getType())) {
                    Paper p = paperRepo.findByJobItemUuid(ji.getUuid());
                    if (p != null) {
                        card.setPaperSpecifications(buildPaperSpec(p));
                        break;
                    }
                }
            }
        }

        return repo.insert(card);
    }

    /** Saves changes to an existing job card. */
    public boolean save(JobCard card) {
        if (card == null) return false;
        if (card.getUuid() == null || card.getUuid().isBlank()) {
            JobCard inserted = repo.insert(card);
            return inserted != null;
        }
        return repo.update(card);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    public static String formatCtpValue(CtpPlate ctp) {
        if (ctp == null || ctp.getQty() <= 0) return "";
        String backing = cleanSelect(ctp.getBacking());
        if (!backing.isEmpty() && !"None".equalsIgnoreCase(backing)) {
            return ctp.getQty() + " + " + backing;
        }
        return String.valueOf(ctp.getQty());
    }

    public static String buildPaperSpec(Paper p) {
        if (p == null) return "";
        StringBuilder sb = new StringBuilder();
        if (p.getQty() > 0) sb.append(p.getQty()).append(" ");
        String unit = cleanSelect(p.getUnits());
        if (!unit.isEmpty()) sb.append(unit).append(" ");
        String size = cleanSelect(p.getSize());
        if (!size.isEmpty()) sb.append(size).append(" ");
        String gsm = cleanSelect(p.getGsm());
        if (!gsm.isEmpty()) sb.append(gsm).append(" GSM ");
        String type = cleanSelect(p.getType());
        if (!type.isEmpty()) sb.append(type);
        return sb.toString().trim();
    }

    private static String cleanSelect(String v) {
        if (v == null || v.isBlank()) return "";
        String t = v.trim();
        return t.toLowerCase().startsWith("select ") ? "" : t;
    }
}
