package com.hungthinh.hungthinh.redis;
import com.hungthinh.hungthinh.models.security.RequestPaths;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.junit.jupiter.api.Assertions.*;

class RequestPathsTest {
    @ParameterizedTest
    @CsvSource(value={
            "/api/auth/login,NULL,NULL,NULL",
            "/building/api/auth/login,/building,/api/auth/login,NULL",
            "/building/api/auth/login,/building,/api,/auth/login",
            "/building/api/auth/%6cogin,/building,/api/auth/login,NULL"
    },nullValues="NULL")
    void contextPathAndServletMappingCannotChangeTheProtectedRoute(String uri,String context,String servlet,String info) {
        var request=new MockHttpServletRequest("POST",uri);
        if(context!=null) request.setContextPath(context);
        if(servlet!=null) request.setServletPath(servlet);
        if(info!=null) request.setPathInfo(info);
        assertEquals("/api/auth/login",RequestPaths.applicationPath(request));
    }
}
