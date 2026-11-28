package mx.edu.utez.libronfc.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class DemoDataInitializer implements ApplicationRunner {
    private final LibraryService store;

    public DemoDataInitializer(LibraryService store) {
        this.store = store;
    }

    @Override
    public void run(ApplicationArguments args) {
        store.initializeDemoData();
    }
}
