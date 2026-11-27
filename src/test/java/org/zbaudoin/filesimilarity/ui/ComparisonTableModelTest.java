package org.zbaudoin.filesimilarity.ui;

import org.junit.Test;
import org.zbaudoin.filesimilarity.domain.comparison.ComparisonResult;
import org.zbaudoin.filesimilarity.domain.comparison.FileComparison;

import java.io.File;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;

public class ComparisonTableModelTest {

    @Test
    public void hidesComparisonsWithZeroScore() {
        FileComparison zeroScore = comparisonWithScore(0);
        FileComparison positiveScore = comparisonWithScore(50);
        FileComparison withoutResult = new FileComparison(new File("file3"), new File("file4"));
        ComparisonTableModel model = new ComparisonTableModel();

        model.setComparisonLines(Arrays.asList(zeroScore, positiveScore, withoutResult));

        assertEquals(2, model.getRowCount());
        assertEquals(positiveScore, model.getComparisonLine(0));
        assertEquals(withoutResult, model.getComparisonLine(1));
    }

    private static FileComparison comparisonWithScore(int score) {
        FileComparison comparison = new FileComparison(new File("file1"), new File("file2"));
        comparison.setResult(new ComparisonResult(score, null));
        return comparison;
    }
}
