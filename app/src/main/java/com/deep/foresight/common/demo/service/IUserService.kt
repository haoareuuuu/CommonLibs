package com.deep.foresight.common.demo.service

import com.deep.foresight.router.core.IProvider

interface IUserService : IProvider {
    fun greet(): String
}
