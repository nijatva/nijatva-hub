package com.nijatva.hub;

import android.os.Bundle;

import com.nijatva.hub.contract.HubContract;
import com.nijatva.hub.contract.HubResult;

/** Release 1 has no processing engine yet; the service answers honestly. */
public class HubServiceImpl extends HubService {

    @Override
    protected HubResult run(String method, String arg, Bundle extras) {
        if (method == null) {
            return HubResult.fail(HubContract.Error.BAD_ARGUMENT, "no method");
        }
        return HubResult.fail(HubContract.Error.NOT_SUPPORTED, method);
    }
}
