package com.rosterly.demo;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** On the public demo, every start (a free server wakes up often) brings fresh demo data. */
@Component
@Profile("demo")
class DemoStartup implements ApplicationRunner {

    private final DemoData data;

    DemoStartup(DemoData data) {
        this.data = data;
    }

    @Override
    public void run(ApplicationArguments args) {
        data.reset();
    }
}
