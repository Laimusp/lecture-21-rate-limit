package course.security;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

record Product(String name) {}

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final List<Product> products = new CopyOnWriteArrayList<>();
    private final Counter created;

    public ProductController(MeterRegistry metrics) {
        created = metrics.counter("catalog.products.created");
    }

    @GetMapping
    List<Product> all() {
        return products;
    }

    @PostMapping
    ResponseEntity<?> create(@RequestBody Product product) {
        if (product.name() == null || product.name().isBlank()) {
            return ResponseEntity.badRequest().body("Укажите название");
        }
        products.add(product);
        created.increment();
        return ResponseEntity.status(201).body(product);
    }
}
