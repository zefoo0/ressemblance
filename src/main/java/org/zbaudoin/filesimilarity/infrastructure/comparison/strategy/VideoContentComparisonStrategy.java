package org.zbaudoin.filesimilarity.infrastructure.comparison.strategy;

import org.zbaudoin.filesimilarity.domain.comparison.ComparisonProgress;
import org.zbaudoin.filesimilarity.domain.comparison.ComparisonBatch;
import org.zbaudoin.filesimilarity.domain.comparison.ComparisonException;
import org.zbaudoin.filesimilarity.domain.comparison.FileComparison;
import org.zbaudoin.filesimilarity.infrastructure.comparison.video.VideoComparisonService;

import java.io.File;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Future;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class VideoContentComparisonStrategy extends AbstractComparisonStrategy {

    private static final int PROGRESSION_EMPREINTE = 10;
    private static final int PROGRESSION_COMPARE = 1;
    private static final long MINIMUM_VIDEO_SIZE_BYTES = 5L * 1024 * 1024;

    private static final Set<String> DEFAULT = Set.of("AVI", "MOV", "FLV", "WMV", "MP4", "MPG",
            "MPEG", "MKV", "M4V", "WEBM", "OGV", "VOB");
    private final VideoComparisonService service = new VideoComparisonService();

    public VideoContentComparisonStrategy() {
        setExtensions(DEFAULT);
    }

    @Override
    public String getLibelle() {
        return "Contenu vidéo";
    }

    @Override
    public int getTotalProgressUnits(ComparisonBatch comparisons) {
        ComparisonBatch comparisonsToProcess = filterComparisonsByFileSize(comparisons);
        return comparisonsToProcess.getAllFiles().size() * PROGRESSION_EMPREINTE
                + comparisons.size() * PROGRESSION_COMPARE;
    }

    @Override
    public void compare(ComparisonBatch comparisons, ComparisonProgress progress) {
        service.startCompare(() -> {
            progress.checkCancellation();
            return false;
        });
        try {
            progress.checkCancellation();
            progress.setCurrentSubtask("Calcul des empreintes");
            ComparisonBatch comparisonsToProcess = filterComparisonsByFileSize(comparisons);
            setZeroResultForSmallFiles(comparisons, comparisonsToProcess);
            Set<File> filesToFingerprint = comparisonsToProcess.getAllFiles();
            int fingerprintsToCompute = service.scheduleFingerprints(filesToFingerprint);
            int fingerprintsCompleted = 0;
            while (fingerprintsCompleted < fingerprintsToCompute) {
                progress.checkCancellation();
                Future<?> completed = service.pollCompletedFingerprint(200);
                if (completed != null) {
                    progress.plus(PROGRESSION_EMPREINTE);
                    fingerprintsCompleted++;
                }
            }

            progress.setCurrentSubtask("Comparaison");
            for (FileComparison comparison : comparisonsToProcess) {
                progress.checkCancellation();
                if (comparison.canImproveResult()) {
                    try {
                        int valeur = compare(comparison.getFile1(), comparison.getFile2());
                        setResult(comparison, valeur);
                    } catch (ComparisonException e) {
                        addErreur(comparison, e);
                    }
                }
                progress.plus(PROGRESSION_COMPARE);
            }
            progress.plus((comparisons.size() - comparisonsToProcess.size()) * PROGRESSION_COMPARE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            CancellationException cancellation = new CancellationException("Calcul des empreintes vidéo interrompu");
            cancellation.initCause(e);
            throw cancellation;
        } finally {
            service.finishCompare();
        }
    }

    private void setZeroResultForSmallFiles(ComparisonBatch comparisons, ComparisonBatch comparisonsToProcess) {
        Set<FileComparison> processableComparisons = new HashSet<>(comparisonsToProcess);
        for (FileComparison comparison : comparisons) {
            if (!processableComparisons.contains(comparison) && comparison.canImproveResult()) {
                setResult(comparison, 0);
            }
        }
    }

    private ComparisonBatch filterComparisonsByFileSize(ComparisonBatch comparisons) {
        List<FileComparison> comparisonsToProcess = comparisons.stream()
                .filter(comparison -> !isSmallVideo(comparison.getFile1()) && !isSmallVideo(comparison.getFile2()))
                .collect(Collectors.toList());
        return new ComparisonBatch(comparisonsToProcess);
    }

    private boolean isSmallVideo(File file) {
        return file.isFile() && file.length() < MINIMUM_VIDEO_SIZE_BYTES;
    }

    private int compare(File f1, File f2) throws ComparisonException {
        try {
            return service.compare(f1, f2);
        } catch (CancellationException e) {
            throw e;
        } catch (Exception e) {
            throw new ComparisonException(e);
        }
    }
}
