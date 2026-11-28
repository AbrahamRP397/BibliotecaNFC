package mx.edu.utez.libronfc.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class DemoDataInitializer implements ApplicationRunner {
    private final LibraryStore store;

    public DemoDataInitializer(LibraryStore store) {
        this.store = store;
    }

    @Override
    public void run(ApplicationArguments args) {
        store.initializeDemoData();
    }
}
