/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.persistence;

/**
 *
 * @author hp
 */

import com.google.gson.*;
import src.main.java.com.smartgrid.model.*;

import java.io.*;
import java.lang.reflect.Type;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;

public class JsonFileRepository<T, ID> implements Repository<T, ID> {
    private final Path filePath;
    private final Gson gson;
    private final Type listType;
    private final Function<T, ID> idExtractor;

    public JsonFileRepository(String filePath, Type listType, Function<T, ID> idExtractor) {
        this.filePath = Paths.get(filePath);
        this.listType = listType;
        this.idExtractor = idExtractor;
        this.gson = createPolymorphicGson();
        ensureFileExists();
    }

    private Gson createPolymorphicGson() {
        JsonDeserializer<GridNode> nodeDeserializer = (json, typeOfT, context) -> {
            JsonObject obj = json.getAsJsonObject();
            String type = obj.has("nodeType") ? obj.get("nodeType").getAsString() : "RESIDENTIAL";
            return switch (type) {
                case "SOLAR" -> context.deserialize(obj, SolarProducerNode.class);
                case "BATTERY" -> context.deserialize(obj, BatteryStorageNode.class);
                default -> context.deserialize(obj, ResidentialConsumerNode.class);
            };
        };
        return new GsonBuilder()
                .setPrettyPrinting()
                .registerTypeAdapter(GridNode.class, nodeDeserializer)
                .create();
    }

    private void ensureFileExists() {
        try {
            if (filePath.getParent() != null) {
                Files.createDirectories(filePath.getParent());
            }
            if (!Files.exists(filePath)) {
                Files.writeString(filePath, "[]");
            }
        } catch (IOException e) {
            System.err.println("Persistence initialization warning: " + e.getMessage());
        }
    }

    @Override
    public void save(T entity) {
        List<T> all = findAll();
        ID id = idExtractor.apply(entity);
        all.removeIf(item -> Objects.equals(idExtractor.apply(item), id));
        all.add(entity);
        saveAll(all);
    }

    @Override
    public void saveAll(List<T> entities) {
        try (Writer writer = new FileWriter(filePath.toFile())) {
            gson.toJson(entities, writer);
        } catch (IOException e) {
            System.err.println("Failed to save JSON data: " + e.getMessage());
        }
    }

    @Override
    public Optional<T> findById(ID id) {
        return findAll().stream()
                .filter(item -> Objects.equals(idExtractor.apply(item), id))
                .findFirst();
    }

    @Override
    public List<T> findAll() {
        try (Reader reader = new FileReader(filePath.toFile())) {
            List<T> list = gson.fromJson(reader, listType);
            return list != null ? new ArrayList<>(list) : new ArrayList<>();
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    @Override
    public void deleteById(ID id) {
        List<T> all = findAll();
        all.removeIf(item -> Objects.equals(idExtractor.apply(item), id));
        saveAll(all);
    }
}
