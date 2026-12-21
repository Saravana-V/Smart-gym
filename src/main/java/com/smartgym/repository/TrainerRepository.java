package com.smartgym.repository;

import com.smartgym.model.*;
import org.springframework.data.mongodb.repository.MongoRepository;


public interface TrainerRepository extends MongoRepository<Trainer, String> {

}
