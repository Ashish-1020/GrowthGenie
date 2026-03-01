package com.example.ragApp.service;



import com.example.ragApp.data.UserProfile;
import com.example.ragApp.dto.UserProfileRequest;
import com.example.ragApp.repository.UserProfileRepository;
import org.springframework.stereotype.Service;

@Service
public class UserProfileService {

    private final UserProfileRepository userRepo;

    public UserProfileService(UserProfileRepository userRepo) {
        this.userRepo = userRepo;
    }

    public UserProfile saveUser(UserProfileRequest request) {

        UserProfile user = new UserProfile();

        user.setUserId(request.userId());
        user.setBusinessName(request.businessName());
        user.setLegalStructure(request.legalStructure());
        user.setPrimaryBusinessCategory(request.primaryBusinessCategory());
        user.setIndustrySector(request.industrySector());
        user.setProductCategory(request.productCategory());
        user.setCity(request.city());
        user.setState(request.state());
        user.setBusinessStage(request.businessStage());
        user.setAnnualTurnover(request.annualTurnover());
        user.setEmployees(request.employees());
        user.setLanguage(request.language());


        return userRepo.save(user);
    }
}
