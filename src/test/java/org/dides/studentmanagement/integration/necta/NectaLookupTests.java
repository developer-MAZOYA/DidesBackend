package org.dides.studentmanagement.integration.necta;

import org.dides.studentmanagement.dto.NectaResultRequest;
import org.dides.studentmanagement.enums.ExaminationType;
import org.dides.studentmanagement.service.Impl.NectaServiceImpl;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NectaLookupTests {

    private final NectaClient client = mock(NectaClient.class);
    private final NectaServiceImpl service = new NectaServiceImpl(client, new NectaResultParser());

    @Test
    void findsArchivedSecondaryResultsWithAnExamYearSuffix() throws Exception {
        String archiveUrl = "https://onlinesys.necta.go.tz/results/2022/csee/results/s9999.htm";
        when(client.isAllowed(archiveUrl)).thenReturn(true);
        when(client.fetch(archiveUrl)).thenReturn(Jsoup.parse("""
                <h3>S9999 Example Secondary School</h3>
                <table><tr><td>S9999/0001</td><td>F</td><td>17</td><td>I</td>
                <td>ENGL - 'C' B/MATH - 'A'</td></tr></table>
                """, archiveUrl));

        var result = service.retrieveResults(new NectaResultRequest(
                ExaminationType.CSEE, "s9999-0001-2022", 2022));

        assertThat(result.found()).isTrue();
        assertThat(result.sourceUrl()).isEqualTo(archiveUrl);
        assertThat(result.examinationNumber()).isEqualTo("S9999/0001");
        assertThat(result.schoolName()).isEqualTo("Example Secondary School");
        assertThat(result.subjects()).hasSize(2);
    }

    @Test
    void readsPrimarySchoolNamesPrintedBeforeTheSchoolCode() throws Exception {
        String url = "https://matokeo.necta.go.tz/results/2025/psle/results/shl_ps9999999.htm";
        when(client.isAllowed(url)).thenReturn(true);
        when(client.fetch(url)).thenReturn(Jsoup.parse("""
                <center>Example Primary School - PS9999999</center>
                <table><tr><td>PS9999999-0001</td><td>123</td><td>F</td>
                <td>Kiswahili - B, English - C, Average Grade - B</td></tr></table>
                """, url));

        var result = service.retrieveResults(new NectaResultRequest(
                ExaminationType.PSLE, "PS9999999/0001", 2025));

        assertThat(result.found()).isTrue();
        assertThat(result.schoolName()).isEqualTo("Example Primary School");
        assertThat(result.averageGrade()).isEqualTo("B");
        assertThat(result.subjects()).hasSize(2);
    }

    @Test
    void readsFtnaGradesFromAnUppercaseCentrePage() throws Exception {
        String url = "https://onlinesys.necta.go.tz/results/2025/ftna/results/S9999.htm";
        when(client.isAllowed(url)).thenReturn(true);
        when(client.fetch(url)).thenReturn(Jsoup.parse("""
                <table>
                  <tr><th>CNO</th><th>PReM NO</th><th>SEX</th><th>AGGT</th><th>DIV</th><th>DETAILED SUBJECTS</th></tr>
                  <tr><td>S9999/0001</td><td></td><td>F</td><td>12</td><td>I</td><td>CIV-'A' ENGL-'C'</td></tr>
                </table>
                """, url));
        var result = service.retrieveResults(new NectaResultRequest(ExaminationType.FTNA, "S9999/0001", 2025));
        assertThat(result.found()).isTrue();
        assertThat(result.points()).isEqualTo("12");
        assertThat(result.subjects()).hasSize(2);
    }

    @Test
    void readsQtOutcomeWithoutRequiringSubjectGrades() throws Exception {
        String url = "https://matokeo.necta.go.tz/results/2023/csee/QT%202023.htm";
        when(client.isAllowed(url)).thenReturn(true);
        when(client.fetch(url)).thenReturn(Jsoup.parse("""
                <table>
                  <tr><th>CNO</th><th>PReM NO</th><th>RESULT</th></tr>
                  <tr><td>M9999/0001</td><td></td><td>PASSED</td></tr>
                  <tr><td>M9999/0002</td><td></td><td>FAILED</td></tr>
                </table>
                """, url));
        var result = service.retrieveResults(new NectaResultRequest(ExaminationType.QT, "m9999-0002", 2023));
        assertThat(result.found()).isTrue();
        assertThat(result.division()).isEqualTo("FAILED");
        assertThat(result.subjects()).isEmpty();
    }

    @Test
    void matchesTheCorrectCentreInTheOfficialQtTextReport() throws Exception {
        String url = "https://onlinesys.necta.go.tz/results/2023/qt/qt.htm";
        when(client.isAllowed(url)).thenReturn(true);
        when(client.fetch(url)).thenReturn(Jsoup.parse("""
                <pre>
                QT 2023 RESULTS FOR : M9998 - First Centre
                0001 F Example Applicant FAILED
                QT 2023 RESULTS FOR : M9999 - Second Centre
                0001 F Example Applicant PASSED
                </pre>
                """, url));
        var result = service.retrieveResults(new NectaResultRequest(ExaminationType.QT, "M9999/0001", 2023));
        assertThat(result.found()).isTrue();
        assertThat(result.schoolName()).isEqualTo("Second Centre");
        assertThat(result.division()).isEqualTo("PASSED");
    }

    @Test
    void rejectsAConflictingExamYearBeforeQueryingNecta() {
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
                .isThrownBy(() -> service.retrieveResults(new NectaResultRequest(
                        ExaminationType.CSEE, "S9999/0001/2023", 2022)))
                .withMessageContaining("year differ");

        verifyNoInteractions(client);
    }
}
