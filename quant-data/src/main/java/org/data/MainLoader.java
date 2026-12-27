package org.data;

import org.data.csv.CsvInstrumentDataBase;
import org.data.csv.DataSaver;
import org.data.yahoofinance.YahooFinanceLoader;
import org.fin.context.CommonGridMode;
import org.fin.instruments.Country;
import org.fin.instruments.Instrument;
import org.fin.instruments.InstrumentService;
import org.fin.loading.DataLoader;
import org.fin.context.DataContextException;
import org.fin.context.FullDataContext;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.ImputationStrategy;
import org.series.imputation.StubImputationStrategy;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.List;

public class MainLoader {

    public static void main(String[] args) throws DataContextException {

        Country country = Country.GB;
        String dirCsv = "C:\\Users\\baran\\Documents\\csv_files";
        List<TimeFrame> timeFrames = List.of(TimeFrame.D);
        List<Instrument> instruments = InstrumentService.findByCountry(country);


        long start = TimeTools.fromDayStringToLong("2020-01-02", ZoneIdEnum.UTC);
        long end = TimeTools.fromDayStringToLong("2026-07-11", ZoneIdEnum.UTC); // clôture de la bougie D du vendredi 10
        DataLoader csvLoader = new CsvInstrumentDataBase(new File(dirCsv).toPath());
        DataLoader yahooFinanceLoader = new YahooFinanceLoader(csvLoader, (DataSaver) csvLoader);
        ImputationStrategy imputationStrategy = new StubImputationStrategy();

        FullDataContext context = new FullDataContext(start, end, imputationStrategy, List.of(csvLoader, yahooFinanceLoader), instruments, timeFrames, CommonGridMode.INTERSECTION, 0.2);


    }
}
